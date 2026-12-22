package uz.ttpu.roomnotes.data.remote

import com.google.gson.annotations.SerializedName
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import uz.ttpu.roomnotes.BuildConfig

data class UserDto(
    val id: Long,
    val login: String,
    @SerializedName("avatar_url") val avatarUrl: String?,
)

interface GitHubService {
    @GET("users")
    suspend fun users(@Query("per_page") perPage: Int = 5): List<UserDto>
}

object ApiInstance {
    private const val BASE_URL = "https://api.github.com/"

    fun createService(baseUrl: String = BASE_URL): GitHubService {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
        }
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(OkHttpClient.Builder().addInterceptor(logging).build())
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(GitHubService::class.java)
    }

    val service: GitHubService by lazy { createService() }
}
