package com.example.book.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.migration.Migration
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserEntity::class,
        AddressEntity::class,
        BookEntity::class,
        FavoriteEntity::class,
        CartItemEntity::class,
        OrderEntity::class,
        OrderItemEntity::class,
        SalesReportEntity::class,
        SalesReportRowEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun userDao(): UserDao
    abstract fun addressDao(): AddressDao
    abstract fun bookDao(): BookDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun cartDao(): CartDao
    abstract fun orderDao(): OrderDao
    abstract fun salesReportDao(): SalesReportDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS order_items (
                        orderId TEXT NOT NULL,
                        bookId TEXT NOT NULL,
                        title TEXT NOT NULL,
                        author TEXT NOT NULL,
                        category TEXT NOT NULL,
                        unitPrice REAL NOT NULL,
                        quantity INTEGER NOT NULL,
                        PRIMARY KEY(orderId, bookId),
                        FOREIGN KEY(orderId) REFERENCES orders(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_order_items_orderId ON order_items(orderId)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sales_report_history (
                        id TEXT NOT NULL PRIMARY KEY,
                        grouping TEXT NOT NULL,
                        targetKey TEXT NOT NULL,
                        targetLabel TEXT NOT NULL,
                        startDate INTEGER NOT NULL,
                        endDate INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        totalSales REAL NOT NULL,
                        totalUnits INTEGER NOT NULL,
                        orderCount INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sales_report_rows (
                        reportId TEXT NOT NULL,
                        rowKey TEXT NOT NULL,
                        label TEXT NOT NULL,
                        quantity INTEGER NOT NULL,
                        orderCount INTEGER NOT NULL,
                        sales REAL NOT NULL,
                        PRIMARY KEY(reportId, rowKey),
                        FOREIGN KEY(reportId) REFERENCES sales_report_history(id)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sales_report_rows_reportId ON sales_report_rows(reportId)")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN stockQuantity INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE books SET inStock = 0")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    UPDATE books
                    SET stockQuantity = abs(random() % 50) + 1,
                        inStock = 1
                    WHERE stockQuantity = 0
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "bookapp_room.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build().also { INSTANCE = it }
            }
        }
    }
}
