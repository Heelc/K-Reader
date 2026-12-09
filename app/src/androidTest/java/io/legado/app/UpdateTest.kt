package io.legado.app

import com.google.gson.Gson
import io.legado.app.help.http.okHttpClient
import io.legado.app.help.update.AppProduct
import io.legado.app.help.update.GithubRelease
import okhttp3.Request
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateTest {

    @Test
    fun 正式版为掌阅提供本仓库的安装包() {
        val request = Request.Builder()
            .url("https://api.github.com/repos/Heelc/K-Reader/releases/latest")
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            assertTrue(response.isSuccessful)
            val release = Gson().fromJson(response.body!!.charStream(), GithubRelease::class.java)
            val packages = release.gitReleaseToAppReleaseInfo(listOf("arm64-v8a"), AppProduct.CORE)
            assertTrue(packages.isNotEmpty())
            assertTrue(packages.all { it.downloadUrl.startsWith(
                "https://github.com/Heelc/K-Reader/releases/download/${release.tagName}/"
            ) })
        }
    }
}
