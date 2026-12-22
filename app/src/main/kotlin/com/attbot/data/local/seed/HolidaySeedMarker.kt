package com.attbot.data.local.seed

/**
 * Remembers which version of the bundled holiday asset has already been merged into Room.
 *
 * Why: [HolidaySeedParser] parses the whole asset and `INSERT OR IGNORE`s every row, which used to
 * happen on **every** app start (asset read + JSON parse + hundreds of inserts + a full summary
 * recompute). The marker turns that into one tiny preferences read after the first launch.
 *
 * Stored outside [com.attbot.domain.model.UserSettings] on purpose: it is internal bookkeeping,
 * not user data, so it is not exported in backups. A restore keeps the marker (the backup already
 * carries the bundled rows with the user's toggles); clearing app data clears it too, which
 * re-seeds correctly.
 */
interface HolidaySeedMarker {
    /** Version last merged, or 0 when the asset has never been seeded. */
    suspend fun seededVersion(): Int

    /** Records [version] after the bundled rows were committed. */
    suspend fun markSeeded(version: Int)

    /**
     * Forgets the marker (used by backup restore, which replaces the holiday table). The next app
     * start re-merges the bundled rows with INSERT OR IGNORE, so rows added by a newer app version
     * are picked up even when the restored file predates them.
     */
    suspend fun reset()
}
