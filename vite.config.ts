import {defineConfig} from "vite";import react from "@vitejs/plugin-react";export default defineConfig({plugins:[react()],build:{outDir:"android/assets/web",rollupOptions:{input:"iptv.html"}}});
