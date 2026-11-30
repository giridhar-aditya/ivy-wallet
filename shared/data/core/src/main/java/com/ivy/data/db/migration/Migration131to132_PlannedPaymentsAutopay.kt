package com.ivy.data.db.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Suppress("MagicNumber", "ClassNaming")
class Migration131to132_PlannedPaymentsAutopay : Migration(131, 132) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE planned_payment_rules ADD COLUMN isAutopay INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE planned_payment_rules ADD COLUMN lastPaidMonth TEXT")
    }
}
