package com.ammar.aiscanner.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.ammar.aiscanner.ui.screens.AnnotateScreen
import com.ammar.aiscanner.ui.screens.DocumentScreen
import com.ammar.aiscanner.ui.screens.ExpensesScreen
import com.ammar.aiscanner.ui.screens.HomeScreen
import com.ammar.aiscanner.ui.screens.OnboardingScreen
import com.ammar.aiscanner.ui.screens.ProcessingDialog
import com.ammar.aiscanner.ui.screens.ReviewScreen
import com.ammar.aiscanner.ui.screens.SaveScreen
import com.ammar.aiscanner.ui.screens.SettingsScreen
import com.ammar.aiscanner.ui.screens.WelcomeScreen

private object Routes {
    const val ONBOARDING = "onboarding"
    const val WELCOME = "welcome"
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val REVIEW = "review/{id}"
    const val SAVE = "save/{id}"
    const val DOC = "doc/{id}"
    const val EXPENSES = "expenses"
    const val ANNOTATE = "annotate/{id}/{page}"
}

/**
 * Workflow:
 * 1 Start (splash, onboarding, welcome, home) -> 2 Capture (camera / photos / PDF)
 * -> 3 AI enhance (ML Kit scanner) -> 4 AI understand (OCR + classify)
 * -> 5 Review & edit -> "Looks good?" (no: rescan) -> 6 Save & share.
 */
@Composable
fun AppRoot(vm: AppViewModel = viewModel()) {
    val nav = rememberNavController()
    val context = androidx.compose.ui.platform.LocalContext.current
    val processing by vm.processing.collectAsStateWithLifecycle()
    val start = remember { if (vm.prefs.onboarded) Routes.WELCOME else Routes.ONBOARDING }

    NavHost(navController = nav, startDestination = start) {
        composable(Routes.ONBOARDING) {
            OnboardingScreen(onDone = {
                vm.prefs.onboarded = true
                nav.navigate(Routes.WELCOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
            })
        }
        composable(Routes.WELCOME) {
            WelcomeScreen(vm = vm, onStart = { nav.navigate(Routes.HOME) { launchSingleTop = true } })
        }
        composable(Routes.HOME) {
            HomeScreen(
                vm = vm,
                openDoc = { id -> nav.navigate("doc/$id") },
                openReview = { id -> nav.navigate("review/$id") },
                openSettings = { nav.navigate(Routes.SETTINGS) },
                openExpenses = { nav.navigate(Routes.EXPENSES) }
            )
        }
        composable(Routes.REVIEW) { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            ReviewScreen(
                vm = vm,
                id = id,
                onBack = { nav.popBackStack() },
                onLooksGood = { nav.navigate("save/$id") },
                onAnnotate = { page -> nav.navigate("annotate/$id/$page") }
            )
        }
        composable(Routes.SAVE) { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            SaveScreen(
                vm = vm,
                id = id,
                onBack = { nav.popBackStack() },
                onSaved = {
                    vm.markUnlocked(id)
                    nav.navigate("doc/$id") { popUpTo(Routes.HOME) }
                    context.findActivity()?.let { com.ammar.aiscanner.ads.AdsManager.onDocumentSaved(it) }
                }
            )
        }
        composable(Routes.DOC) { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            DocumentScreen(
                vm = vm,
                id = id,
                onBack = { nav.popBackStack() },
                onEdit = { nav.navigate("review/$id") }
            )
        }
        composable(Routes.EXPENSES) {
            ExpensesScreen(vm = vm, onBack = { nav.popBackStack() }, openDoc = { id -> nav.navigate("doc/$id") })
        }
        composable(Routes.ANNOTATE) { entry ->
            AnnotateScreen(
                vm = vm,
                id = entry.arguments?.getString("id").orEmpty(),
                pageIndex = entry.arguments?.getString("page")?.toIntOrNull() ?: 0,
                onDone = { nav.popBackStack() }
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(vm = vm, onBack = { nav.popBackStack() })
        }
    }

    processing?.let { ProcessingDialog(it) }
}
