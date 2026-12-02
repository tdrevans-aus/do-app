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
};
