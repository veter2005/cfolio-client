package cc.vmukha.cfolio

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import cc.vmukha.cfolio.ui.home.HomeScreen
import cc.vmukha.cfolio.ui.login.LoginScreen
import cc.vmukha.cfolio.ui.login.LoginViewModel
import cc.vmukha.cfolio.ui.theme.CfolioTheme

// AppCompatActivity (FragmentActivity) нужна для BiometricPrompt.
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as CfolioApp
        setContent {
            CfolioTheme {
                val nav = rememberNavController()
                NavHost(nav, startDestination = "login") {
                    composable("login") {
                        val vm: LoginViewModel = viewModel(factory = LoginViewModel.factory(app))
                        LoginScreen(vm, this@MainActivity) {
                            nav.navigate("home") { popUpTo("login") { inclusive = true } }
                        }
                    }
                    composable("home") {
                        HomeScreen(app.auth) {
                            app.auth.logout()
                            nav.navigate("login") { popUpTo("home") { inclusive = true } }
                        }
                    }
                }
            }
        }
    }
}
