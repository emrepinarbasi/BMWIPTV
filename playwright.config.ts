import {defineConfig} from '@playwright/test';
export default defineConfig({testDir:'tests',use:{baseURL:'http://127.0.0.1:5186',browserName:'chromium'},webServer:{command:'npm run dev',url:'http://127.0.0.1:5186/iptv.html',reuseExistingServer:true}});
