package cc.vmukha.cfolio

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import cc.vmukha.cfolio.ui.login.LoginScreen
import cc.vmukha.cfolio.ui.login.LoginViewModel
import cc.vmukha.cfolio.ui.portfolio.AddAssetScreen
import cc.vmukha.cfolio.ui.portfolio.AddAssetViewModel
import cc.vmukha.cfolio.ui.portfolio.PortfolioScreen
import cc.vmukha.cfolio.ui.portfolio.PortfolioViewModel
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
                        val vm: PortfolioViewModel = viewModel(factory = PortfolioViewModel.factory(app.auth))
                        val toLogin = {
                            app.auth.logout()
                            nav.navigate("login") { popUpTo("home") { inclusive = true } }
                        }
                        // После добавления актива — обновить портфель.
                        val added = it.savedStateHandle.getStateFlow("asset_added", false)
                        androidx.compose.runtime.LaunchedEffect(Unit) {
                            added.collect { v -> if (v) { it.savedStateHandle["asset_added"] = false; vm.refresh() } }
                        }
                        PortfolioScreen(vm, app.auth.user?.username ?: "", onAdd = { nav.navigate("add") },
                            onLogout = toLogin, onUnauthorized = toLogin)
                    }
                    composable("add") {
                        val vm: AddAssetViewModel = viewModel(factory = AddAssetViewModel.factory(app.auth))
                        AddAssetScreen(vm,
                            onBack = { nav.popBackStack() },
                            onDone = {
                                nav.previousBackStackEntry?.savedStateHandle?.set("asset_added", true)
                                nav.popBackStack()
                            },
                            onUnauthorized = {
                                app.auth.logout()
                                nav.navigate("login") { popUpTo(0) { inclusive = true } }
                            })
                    }
                }
            }
        }
    }
}
