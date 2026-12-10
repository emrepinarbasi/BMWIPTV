package tr.emre.bmwiptv;

import android.content.Context;
import android.net.Uri;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.*;
import fi.iki.elonen.NanoHTTPD;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** APK-owned loopback service: static UI, private provider sessions, and provider media access. */
public final class AppServer extends NanoHTTPD {
    final Context context;
    private JSONObject sessions = new JSONObject();
    private final Map<String,JSONObject> details = new ConcurrentHashMap<>();
    private final ExecutorService requests = Executors.newFixedThreadPool(6);
    AppServer(Context context) throws Exception { super("127.0.0.1",5176); this.context=context; clearDvrCache(new File(context.getCacheDir(),"live-dvr"));loadSessions(); }
    private static void clearDvrCache(File file){File[] children=file.listFiles();if(children!=null)for(File child:children)clearDvrCache(child);file.delete();}
    private File store(){return new File(context.getFilesDir(),"provider-sessions.bin");}
    private SecretKey key() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias("kare-provider-v1"))return (SecretKey)ks.getKey("kare-provider-v1",null);
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder("kare-provider-v1",KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }
    private synchronized void loadSessions() throws Exception {
        if(store().isFile()){
            byte[] bytes=Files.readAllBytes(store().toPath());Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Arrays.copyOfRange(bytes,0,12)));
            sessions=new JSONObject(new String(cipher.doFinal(Arrays.copyOfRange(bytes,12,bytes.length)),StandardCharsets.UTF_8));
        }
        // One-time, app-private migration prepared from this user's existing encrypted desktop session.
        File migration=new File(context.getFilesDir(),"session-migration.json");
        if(migration.isFile()) {JSONObject imported=new JSONObject(new String(Files.readAllBytes(migration.toPath()),StandardCharsets.UTF_8));Iterator<String> it=imported.keys();while(it.hasNext()){String id=it.next();sessions.put(id,imported.getJSONObject(id));}saveSessions();Files.delete(migration.toPath());}
    }
    private synchronized void saveSessions() throws Exception {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());
        byte[] encrypted=cipher.doFinal(sessions.toString().getBytes(StandardCharsets.UTF_8));
        File temp=new File(context.getFilesDir(),"provider-sessions.next");
        try(FileOutputStream out=new FileOutputStream(temp)){out.write(cipher.getIV());out.write(encrypted);out.getFD().sync();}
        Files.move(temp.toPath(),store().toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }
    static String sampleUrl(String path) {
        return path.contains("sintel") ? "https://media.w3.org/2010/05/sintel/trailer.mp4"
            : path.contains("dream") ? "https://media.w3.org/2010/05/video/movie_300.mp4"
            : "https://media.w3.org/2010/05/bunny/movie.mp4";
    }
    static String enc(String s){try{return URLEncoder.encode(s,"UTF-8").replace("+","%20");}catch(Exception e){throw new IllegalArgumentException();}}
    static String hash(String text) throws Exception {byte[] digest=MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));StringBuilder out=new StringBuilder();for(byte b:digest)out.append(String.format("%02x",b));return out.toString();}
    static HttpURLConnection connect(String address,String range,int readTimeout) throws IOException {
        URL url=new URL(address);String protocol=url.getProtocol();if(!protocol.equals("http")&&!protocol.equals("https"))throw new IOException("Invalid scheme");
        HttpURLConnection c=(HttpURLConnection)url.openConnection();c.setConnectTimeout(6000);c.setReadTimeout(readTimeout);c.setRequestProperty("User-Agent","BMW-IPTV/1.0");c.setRequestProperty("Accept-Encoding","identity");if(range!=null)c.setRequestProperty("Range",range);c.setInstanceFollowRedirects(true);return c;
    }
    static byte[] readBounded(InputStream in,int limit) throws IOException {ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] bytes=new byte[32768];int n;while((n=in.read(bytes))!=-1){if(out.size()+n>limit)throw new IOException("Response too large");out.write(bytes,0,n);}return out.toByteArray();}
    private Object api(JSONObject s,String action,String param,String value) throws Exception {
        String address=s.getString("base")+"/player_api.php?username="+enc(s.getString("username"))+"&password="+enc(s.getString("password"));
        if(action!=null)address+="&action="+enc(action);if(param!=null)address+="&"+enc(param)+"="+enc(value);
        HttpURLConnection c=connect(address,null,15000);try{if(c.getResponseCode()!=200)throw new IOException("Provider unavailable");return new JSONTokener(new String(readBounded(c.getInputStream(),32*1024*1024),StandardCharsets.UTF_8)).nextValue();}finally{c.disconnect();}
    }
    private JSONObject detail(JSONObject s,String token,String kind,String id) throws Exception {String k=token+":"+kind+":"+id;JSONObject cached=details.get(k);if(cached!=null)return cached;JSONObject data=(JSONObject)api(s,kind.equals("series")?"get_series_info":"get_vod_info",kind.equals("series")?"series_id":"vod_id",id);details.put(k,data);if(details.size()>100)details.remove(details.keySet().iterator().next());return data;}
    private synchronized String resource(JSONObject s,String token,String address) throws Exception {String k=hash(address).substring(0,32);s.getJSONObject("resources").put(k,address);return "/api/stream/"+token+"/"+k+(address.endsWith(".ts")?"?format=mpegts":address.endsWith(".m3u8")?"?format=hls":"");}
    synchronized String resolveStream(String address) throws Exception {Uri u=Uri.parse(address);String[] p=u.getPath().split("/");if(p.length<5)throw new IOException();JSONObject s=sessions.optJSONObject(p[3]);if(s==null)throw new IOException();String upstream=s.getJSONObject("resources").getString(p[4]);if("mpegts".equals(u.getQueryParameter("format")))upstream=upstream.replaceAll("\\.m3u8($|\\?)",".ts$1");return upstream;}
    private JSONObject account(JSONObject auth) throws Exception {JSONObject user=auth.optJSONObject("user_info");if(user==null||user.optInt("auth")!=1||(!user.optString("status").isEmpty()&&!"Active".equals(user.optString("status"))))throw new AuthException();long exp=user.optLong("exp_date",0);JSONArray formats=user.optJSONArray("allowed_output_formats");String format="hls";if(formats!=null&&!formats.toString().contains("m3u8")&&formats.toString().contains("ts"))format="mpegts";return new JSONObject().put("expiresAt",exp>0?Instant.ofEpochSecond(exp).toString():JSONObject.NULL).put("liveFormat",format);}
    private static String text(Object v){if(v==null||v==JSONObject.NULL)return "";if(v instanceof JSONObject)return "";return String.valueOf(v).replaceAll("<[^>]*>","");}
    private static String first(JSONObject o,String... keys){for(String key:keys){String value=text(o.opt(key));if(!value.trim().isEmpty()&&!value.equals("0"))return value;}return "";}
    private static Response.IStatus httpStatus(int code){
        Response.Status known=Response.Status.lookup(code);if(known!=null)return known;
        return new Response.IStatus(){public int getRequestStatus(){return code;}public String getDescription(){return code+(code==502?" Bad Gateway":code==429?" Too Many Requests":" Error");}};
    }
    private static class AuthException extends IOException {}
    private Response json(int code,JSONObject data){Response r=newFixedLengthResponse(httpStatus(code),"application/json; charset=utf-8",data.toString());r.addHeader("Cache-Control","no-store");return r;}
    private Response error(int code,String message){try{return json(code,new JSONObject().put("error",message));}catch(Exception e){return newFixedLengthResponse(Response.Status.INTERNAL_ERROR,"text/plain","İşlem tamamlanamadı.");}}
    @Override public Response serve(IHTTPSession request) {
        String path=request.getUri();Map<String,String> q=request.getParms();String token=q.getOrDefault("token","");
        try {
            String host=request.getHeaders().getOrDefault("host","");if(!host.equals("127.0.0.1:5176")&&!host.equals("localhost:5176"))return error(403,"Erişim reddedildi.");
            String origin=request.getHeaders().get("origin");if(origin!=null&&!origin.equals("http://127.0.0.1:5176"))return error(403,"Erişim reddedildi.");
            if(path.equals("/api/connect")&&request.getMethod()==Method.POST){
                Map<String,String> body=new HashMap<>();request.parseBody(body);JSONObject input=new JSONObject(body.getOrDefault("postData","{}"));
                String base=input.getString("address").trim();if(!base.matches("^https?://.*"))base="http://"+base;URI uri=new URI(base);base=uri.getScheme()+"://"+uri.getRawAuthority();if(uri.getUserInfo()!=null||uri.getHost()==null)throw new IOException();
                JSONObject s=new JSONObject().put("base",base).put("username",input.getString("username").trim()).put("password",input.getString("password")).put("resources",new JSONObject());
                String prefix=hash(base+"|"+s.getString("username")).substring(0,16);s.put("prefix",prefix);JSONObject acc=account((JSONObject)api(s,null,null,null));s.put("account",acc).put("expires",System.currentTimeMillis()+8*3600000L);token=UUID.randomUUID().toString();
                JSONArray items=new JSONArray(),warnings=new JSONArray();String[][] types={{"live","get_live_streams","get_live_categories"},{"movie","get_vod_streams","get_vod_categories"},{"series","get_series","get_series_categories"}};
                for(String[] type:types){try{Future<Object> listRequest=requests.submit(()->api(s,type[1],null,null));Future<Object> catsRequest=requests.submit(()->api(s,type[2],null,null));JSONArray list=(JSONArray)listRequest.get(),cats=(JSONArray)catsRequest.get();Map<String,String> names=new HashMap<>();for(int n=0;n<cats.length();n++){JSONObject c=cats.getJSONObject(n);names.put(c.optString("category_id"),c.optString("category_name"));}
                    for(int n=0;n<list.length();n++){JSONObject e=list.getJSONObject(n);String id=e.optString(type[0].equals("series")?"series_id":"stream_id"),cat=e.optString("category_id","other");if(id.isEmpty())continue;JSONObject item=new JSONObject().put("id",prefix+":"+type[0]+":"+id).put("kind",type[0]).put("name",e.optString("name","Adsız içerik")).put("category",names.getOrDefault(cat,"Diğer")).put("categoryId",prefix+":"+type[0]+":"+cat).put("image",first(e,"stream_icon","cover")).put("year",e.optString("year"));
                        if(type[0].equals("series"))item.put("seriesId",id);else{String ext=type[0].equals("live")?(acc.getString("liveFormat").equals("mpegts")?"ts":"m3u8"):e.optString("container_extension","mp4").replaceAll("[^a-zA-Z0-9]","");item.put("url",resource(s,token,base+"/"+type[0]+"/"+enc(s.getString("username"))+"/"+enc(s.getString("password"))+"/"+enc(id)+"."+ext));}items.put(item);}
                }catch(Exception e){warnings.put(type[0]);}}
                if(items.length()==0)return error(502,"İçerik listesi alınamadı.");sessions.put(token,s);saveSessions();return json(200,new JSONObject().put("items",items).put("token",token).put("name",input.optString("name",uri.getHost())).put("warnings",warnings).put("expiresAt",acc.opt("expiresAt")).put("liveFormat",acc.getString("liveFormat")));
            }
            if(path.equals("/api/session")&&request.getMethod()==Method.POST){Map<String,String> body=new HashMap<>();request.parseBody(body);token=new JSONObject(body.getOrDefault("postData","{}")).optString("token");JSONObject s=sessions.optJSONObject(token);if(s==null)return error(401,"Oturum bulunamadı. Kaynağı yeniden bağla.");if(s.optLong("expires")<System.currentTimeMillis()){s.put("account",account((JSONObject)api(s,null,null,null))).put("expires",System.currentTimeMillis()+8*3600000L);saveSessions();}return json(200,s.getJSONObject("account"));}
            if(path.equals("/api/info")||path.equals("/api/episodes")||path.equals("/api/guide")){
                JSONObject s=sessions.optJSONObject(token);if(s==null)return error(401,"Oturum sona erdi.");String id=q.getOrDefault("id","");if(!id.matches("[0-9]+"))return error(400,"Geçersiz içerik.");
                if(path.equals("/api/guide")){JSONObject response=(JSONObject)api(s,"get_short_epg","stream_id",id);JSONArray rows=response.optJSONArray("epg_listings"),items=new JSONArray();if(rows!=null)for(int n=0;n<Math.min(12,rows.length());n++){JSONObject e=rows.getJSONObject(n);items.put(new JSONObject().put("title",decode(e.optString("title"))).put("description",decode(e.optString("description"))).put("start",e.optString("start")).put("end",e.optString("end")));}return json(200,new JSONObject().put("items",items));}
                String kind=path.equals("/api/episodes")?"series":q.getOrDefault("kind","");if(!kind.equals("movie")&&!kind.equals("series"))return error(400,"Geçersiz içerik.");JSONObject result=detail(s,token,kind,id),info=result.optJSONObject("info");if(info==null)info=new JSONObject();
                if(path.equals("/api/info"))return json(200,new JSONObject().put("description",first(info,"plot","description")).put("cast",first(info,"cast","actors")).put("director",first(info,"director")).put("genre",first(info,"genre")).put("year",first(info,"year","releasedate","releaseDate","release_date")).put("rating",first(info,"rating")).put("duration",first(info,"duration")));
                JSONObject seasons=result.optJSONObject("episodes");JSONArray items=new JSONArray();if(seasons!=null){List<String> keys=new ArrayList<>();seasons.keys().forEachRemaining(keys::add);keys.sort(Comparator.comparingInt(Integer::parseInt));for(String season:keys){JSONArray rows=seasons.optJSONArray(season);if(rows==null)continue;List<JSONObject> sorted=new ArrayList<>();for(int n=0;n<rows.length();n++)sorted.add(rows.getJSONObject(n));sorted.sort(Comparator.comparingInt(e->e.optInt("episode_num")));for(JSONObject e:sorted){String ext=e.optString("container_extension","mp4").replaceAll("[^a-zA-Z0-9]","");items.put(new JSONObject().put("id",s.getString("prefix")+":episode:"+e.getString("id")).put("name","S"+season+" · B"+e.optInt("episode_num")+" — "+e.optString("title","Bölüm")).put("kind","series").put("episode",e.optInt("episode_num")).put("category","Bölümler").put("categoryId",s.getString("prefix")+":episodes:"+id).put("url",resource(s,token,s.getString("base")+"/series/"+enc(s.getString("username"))+"/"+enc(s.getString("password"))+"/"+e.getString("id")+"."+ext)));}}}saveSessions();return json(200,new JSONObject().put("items",items));
            }
            if(path.startsWith("/api/image/")){String t=path.substring("/api/image/".length());if(!sessions.has(t))return error(401,"Oturum bulunamadı.");HttpURLConnection c=connect(q.getOrDefault("url",""),null,8000);try{String type=c.getContentType();if(c.getResponseCode()!=200||type==null||!type.startsWith("image/"))return error(404,"Görsel bulunamadı.");byte[] bytes=readBounded(c.getInputStream(),8*1024*1024);Response r=newFixedLengthResponse(Response.Status.OK,type,new ByteArrayInputStream(bytes),bytes.length);r.addHeader("Cache-Control","private, max-age=86400");return r;}finally{c.disconnect();}}
            if(path.startsWith("/api/stream/")){String t=path.split("/")[3];return proxy(request,resolveStream("http://127.0.0.1:5176"+path+(request.getQueryParameterString()==null?"":"?"+request.getQueryParameterString())),sessions.getJSONObject(t),t);}
            if(path.startsWith("/sample/")){return proxy(request,sampleUrl(path),null,null);}
            if(path.startsWith("/api/"))return error(404,"İşlem bulunamadı.");
            String asset=path.equals("/")?"index.html":path.substring(1);if(asset.contains(".."))return error(403,"Erişim reddedildi.");
            try {InputStream in=context.getAssets().open("web/"+asset);String mime=asset.endsWith(".js")?"application/javascript":asset.endsWith(".css")?"text/css":asset.endsWith(".png")?"image/png":asset.endsWith(".svg")?"image/svg+xml":"text/html";Response r=newChunkedResponse(Response.Status.OK,mime,in);r.addHeader("Cache-Control",asset.startsWith("assets/")?"public, max-age=31536000, immutable":"no-cache");return r;}catch(IOException e){return error(404,"Dosya bulunamadı.");}
        }catch(AuthException e){return error(401,"Giriş doğrulanamadı. Adres, kullanıcı adı ve şifreyi kontrol et.");}
        catch(Exception e){return error(502,"Sağlayıcı yanıt vermedi. Bağlantını kontrol edip yeniden dene.");}
    }
    private static String decode(String v){try{return new String(Base64.decode(v,Base64.DEFAULT),StandardCharsets.UTF_8);}catch(Exception e){return v;}}
    private Response proxy(IHTTPSession request,String address,JSONObject s,String token) throws Exception {
        HttpURLConnection c=connect(address,request.getHeaders().get("range"),10000);int status=c.getResponseCode();if(status<200||status>=300){c.disconnect();return error(status>=400&&status<=599?status:502,"Sağlayıcı bu yayını açamadı.");}
        String type=c.getContentType();if(type==null)type="application/octet-stream";
        if(type.toLowerCase().contains("mpegurl")||address.endsWith(".m3u8")){
            String manifest=new String(readBounded(c.getInputStream(),2*1024*1024),StandardCharsets.UTF_8);URL base=c.getURL();c.disconnect();StringBuilder out=new StringBuilder();
            for(String line:manifest.split("\\n")){if(line.startsWith("#")){Matcher m=Pattern.compile("URI=\"([^\"]+)\"").matcher(line);StringBuffer rewritten=new StringBuffer();while(m.find())m.appendReplacement(rewritten,Matcher.quoteReplacement("URI=\""+resource(s,token,new URL(base,m.group(1)).toString())+"\""));m.appendTail(rewritten);out.append(rewritten);}else if(!line.trim().isEmpty())out.append(resource(s,token,new URL(base,line.trim()).toString()));out.append('\n');}return newFixedLengthResponse(Response.Status.OK,"application/vnd.apple.mpegurl",out.toString());
        }
        InputStream stream=new FilterInputStream(c.getInputStream()){@Override public void close()throws IOException{try{super.close();}finally{c.disconnect();}}};long length=c.getContentLengthLong();Response.IStatus code=httpStatus(status);Response response=length>=0?newFixedLengthResponse(code,type,stream,length):newChunkedResponse(code,type,stream);
        for(String h:new String[]{"Content-Range","Accept-Ranges"})if(c.getHeaderField(h)!=null)response.addHeader(h,c.getHeaderField(h));response.addHeader("Cache-Control","no-store");return response;
    }
    @Override public void stop(){super.stop();requests.shutdownNow();}
}
