package com.fengfeng.notebook.di

import android.content.Context
import androidx.room.Room
import com.fengfeng.notebook.BuildConfig
import com.fengfeng.notebook.data.ai.AiFailureReporter
import com.fengfeng.notebook.data.ai.AppAiFailureReporter
import com.fengfeng.notebook.data.ai.VoiceEntryRepository
import com.fengfeng.notebook.data.config.ConfigRepository
import com.fengfeng.notebook.data.config.SecureStore
import com.fengfeng.notebook.data.db.AppDatabase
import com.fengfeng.notebook.data.db.BirthdayDao
import com.fengfeng.notebook.data.db.ExerciseDao
import com.fengfeng.notebook.data.db.FishingDao
import com.fengfeng.notebook.data.db.LedgerDao
import com.fengfeng.notebook.data.db.MailBackupDao
import com.fengfeng.notebook.data.db.MediaJobDao
import com.fengfeng.notebook.data.db.NotificationDao
import com.fengfeng.notebook.data.db.OptionDao
import com.fengfeng.notebook.data.db.SocialDao
import com.fengfeng.notebook.notification.NotificationService
import com.fengfeng.notebook.network.FeishuApi
import com.fengfeng.notebook.network.FeishuClient
import com.fengfeng.notebook.network.TenantTokenManager
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    const val BASE_URL = "https://open.feishu.cn/"

    /**
     * ⚠️ `encodeDefaults = true` 必须开：
     * OAuth 换 token 时 grant_type 等字段是带默认值的，不编码会得到空 body。
     */
    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        encodeDefaults = true
        // 飞书会把空列表返回成 `"items": null`，这里用属性默认值兜住，
        // 否则会抛 "Expected start of the array '[', but had 'n' instead"
        coerceInputValues = true
    }

    @Provides
    @Singleton
    fun provideOkHttp(): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BODY
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
            redactHeader("Authorization")
        }
        return OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(300, TimeUnit.SECONDS)
            .writeTimeout(300, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor(logging)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, json: Json): Retrofit = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides
    @Singleton
    fun provideFeishuApi(retrofit: Retrofit): FeishuApi = retrofit.create(FeishuApi::class.java)

    // ─────────── 本地库 ───────────

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME)
            .setJournalMode(androidx.room.RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addMigrations(
                AppDatabase.MIGRATION_8_9,
                AppDatabase.MIGRATION_9_10,
                AppDatabase.MIGRATION_10_11,
                AppDatabase.MIGRATION_11_12,
                AppDatabase.MIGRATION_12_13,
            )
            // 还没发布、无历史数据，其它结构变更直接重建
            .fallbackToDestructiveMigration()
            .build()

    @Provides
    fun provideLedgerDao(db: AppDatabase): LedgerDao = db.ledgerDao()

    @Provides
    fun provideExerciseDao(db: AppDatabase): ExerciseDao = db.exerciseDao()

    @Provides
    fun provideSocialDao(db: AppDatabase): SocialDao = db.socialDao()

    @Provides
    fun provideFishingDao(db: AppDatabase): FishingDao = db.fishingDao()

    @Provides
    fun provideBirthdayDao(db: AppDatabase): BirthdayDao = db.birthdayDao()

    @Provides
    fun provideOptionDao(db: AppDatabase): OptionDao = db.optionDao()

    @Provides
    fun provideMediaJobDao(db: AppDatabase): MediaJobDao = db.mediaJobDao()

    @Provides
    fun provideNotificationDao(db: AppDatabase): NotificationDao = db.notificationDao()

    @Provides
    fun provideMailBackupDao(db: AppDatabase): MailBackupDao = db.mailBackupDao()

    // ─────────── 配置 ───────────

    @Provides
    @Singleton
    fun provideSecureStore(@ApplicationContext context: Context): SecureStore = SecureStore(context)

    @Provides
    @Singleton
    fun provideConfigRepository(
        @ApplicationContext context: Context,
        secureStore: SecureStore,
    ): ConfigRepository = ConfigRepository(context, secureStore)

    @Provides
    @Singleton
    fun provideAiFailureReporter(notifications: NotificationService): AiFailureReporter =
        AppAiFailureReporter(notifications)

    @Provides
    @Singleton
    fun provideVoiceEntryRepository(
        ledgerDao: LedgerDao,
        exerciseDao: ExerciseDao,
        socialDao: SocialDao,
        fishingDao: FishingDao,
        birthdayDao: BirthdayDao,
        reporter: AiFailureReporter,
    ): VoiceEntryRepository = VoiceEntryRepository.create(
        ledgerDao,
        exerciseDao,
        socialDao,
        fishingDao,
        birthdayDao,
        reporter,
    )

    // ─────────── 网络 ───────────

    @Provides
    @Singleton
    fun provideTokenManager(api: FeishuApi, config: ConfigRepository): TenantTokenManager =
        TenantTokenManager(api, config)

    @Provides
    @Singleton
    fun provideFeishuClient(
        api: FeishuApi,
        tokens: TenantTokenManager,
        config: ConfigRepository,
    ): FeishuClient = FeishuClient(api, tokens, config)
}
