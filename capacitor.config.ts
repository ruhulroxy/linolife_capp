import type { CapacitorConfig } from '@capacitor/cli';

const config: CapacitorConfig = {
  appId: 'co.linolife.app',
  appName: 'Lino Life',
  webDir: 'www',
  // Match the hosted app canvas during full-document WebView navigation.
  backgroundColor: '#ffffff',
  appendUserAgent: 'LinoLifeNative/capp/1',
  server: {
    errorPath: 'offline.html',
    url: 'https://linolife.co/capp'
  },
  android: {
    // The hosted capp uses browser maps. Native Maps eagerly initializes its
    // renderer on the Activity's main thread, delaying the first app frame.
    includePlugins: [
      '@capacitor/app',
      '@capacitor/barcode-scanner',
      '@capacitor/camera',
      '@capacitor/geolocation',
      '@capacitor/push-notifications',
      '@capacitor/screen-orientation'
    ]
  },
  plugins: {
    App: { disableBackButtonHandler: true },
    PushNotifications: {
      presentationOptions: ['badge', 'sound', 'banner', 'list']
    }
  }
};

export default config;
