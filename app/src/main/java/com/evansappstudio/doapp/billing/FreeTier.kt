package com.evansappstudio.doapp.billing

/**
 * Free-tier cap and the Play product ids. This is the only place they live.
 *
 * [ACTIVE_REMINDER_CAP] is how many of your own not-done reminders ("own Dos") can exist
 * without Do Unlimited, repeating or not. Spec 17 section E (Tim, 2 Dec 2026): Stuff You
 * Should Do jobs ([isCatalogueJob], stored as Reminder.catalogueJob) never count, however they
 * were added; typed, shared, spoken, widget, tile, deep link and assistant reminders do.
 * Renaming a catalogue job in Edit makes it one of your own. Every check (add, restore,
 * the rename, the agent layer through add, and the "4 of 5 free" line) counts own Dos only;
 * the Do Cloud server does no counting of its own (cloud/CONTRACT.md). It is the only
 * free-tier limit (decision of 27 Nov 2026: there is no separate repeating cap). Null or 0
 * turns the cap off. An active subscription always removes it. There is no time trial.
 *
 * Do Unlimited is the auto-renewing subscription [PRODUCT_ID] with one base
 * plan [BASE_PLAN_ID] and one new-customer offer [INTRO_OFFER_ID]. Prices
 * always come from Play.
 */
object FreeTier {
    val ACTIVE_REMINDER_CAP: Int? = 5

    const val PRODUCT_ID = "do_unlimited"
    const val BASE_PLAN_ID = "annual"
    const val INTRO_OFFER_ID = "first-year"

    private const val MANAGE_URL = "https://play.google.com/store/account/subscriptions"

    /** Spec 17 section E: a reminder created from [source] is a catalogue job, which never counts. */
    fun isCatalogueJob(source: com.evansappstudio.doapp.alarm.ReminderSource): Boolean =
        source == com.evansappstudio.doapp.alarm.ReminderSource.CATALOGUE

    /** [activeOwnCount] is the not-done own Dos (catalogue jobs left out). */
    fun blocksAdd(activeOwnCount: Int, unlocked: Boolean, cap: Int? = ACTIVE_REMINDER_CAP): Boolean {
        if (unlocked) return false
        if (cap == null || cap <= 0) return false
        return activeOwnCount >= cap
    }

    fun capLabel(cap: Int? = ACTIVE_REMINDER_CAP): String = when (cap) {
        null, 0 -> "none"
        else -> cap.toString()
    }

    /** Play's management page for Do Unlimited (Play deep link with sku and package). */
    fun manageSubscriptionUrl(packageName: String, productId: String = PRODUCT_ID): String =
        "$MANAGE_URL?sku=$productId&package=$packageName"
}
