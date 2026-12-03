// Site settings. Things Tim must supply are marked TIM.
import { PLAY_PACKAGE, SITE_ORIGIN } from './lib/listcode.js';

export const SITE = {
  origin: SITE_ORIGIN,
  name: 'Do',
  publisher: 'Evans App Studio',
  // TIM: the store listing URL once Do is live. This is the standard listing URL for the
  // package id in docs/web/LIST-FORMAT.md, so it should already be right.
  playUrl: 'https://play.google.com/store/apps/details?id=' + PLAY_PACKAGE,
  locale: 'en_US',
  // TIM: the contact address, used on the privacy, terms and suggest pages (mailto links).
  // This is a placeholder on the studio's domain: create the mailbox or change it here, then
  // set contactEmailConfirmed to true (npm run check-golive fails until then).
  contactEmail: 'hello@evansappstudio.co.uk',
  contactEmailConfirmed: false,
  // The social share image (1200 by 630), made by npm run og-image.
  ogImage: '/og.png',
  ogImageAlt: 'Do: reminders that will not let you forget. Stuff You Should Do, the things people forget and how often to do them.',
};
