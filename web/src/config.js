// Site settings. Things Tim must supply are marked TIM.
import { PLAY_PACKAGE, SITE_ORIGIN } from './lib/listcode.js';

export const SITE = {
  origin: SITE_ORIGIN,
  name: 'Do',
  publisher: 'Evans App Studio',
  // TIM: the store listing URL once Do is live. This is the standard listing URL for the
  // package id in docs/web/LIST-FORMAT.md, so it should already be right.
  playUrl: 'https://play.google.com/store/apps/details?id=' + PLAY_PACKAGE,
  // iPhone (Tim, 4 Dec 2026). While iphoneLive is false, the site shows a "Do for iPhone"
  // button that goes to /iphone/ (coming soon), and visits to that page gauge demand.
  // TIM: when Do is in the App Store, set iphoneLive to true and appStoreUrl to its
  // apps.apple.com/app/id... address; Apple's official badge then links straight there.
  iphoneLive: false,
  appStoreUrl: null,
  // TIM: to count visits to /iphone/, turn on Web Analytics for the do-website project in
  // Vercel, then set this to true. Until then nothing is counted (no analytics anywhere).
  countIphoneVisits: false,
  // TIM: the home page video (Tim, 4 Dec 2026). Set youtubeId to the video's id (the part
  // after v= in a YouTube link). Until then the hero shows the phone picture instead.
  // Nothing loads from YouTube until a visitor presses play (privacy-enhanced mode).
  youtubeId: null,
  videoTitle: 'See how Do works',
  locale: 'en_US',
  // The contact address, used on the privacy, terms and suggest pages (mailto links).
  // Tim gave this address on 3 Dec 2026, so contactEmailConfirmed is true.
  contactEmail: 'evansappstudio@gmail.com',
  contactEmailConfirmed: true,
  // The social share image (1200 by 630), made by npm run og-image.
  ogImage: '/og.png',
  ogImageAlt: 'Do: reminders that will not let you forget. Stuff You Should Do, the things people forget and how often to do them.',
};
