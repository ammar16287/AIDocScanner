package com.ammar.aiscanner.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.ammar.aiscanner.ui.screens.DocumentScreen
import com.ammar.aiscanner.ui.screens.HomeScreen
import com.ammar.aiscanner.ui.screens.OnboardingScreen
import com.ammar.aiscanner.ui.screens.ProcessingDialog
import com.ammar.aiscanner.ui.screens.ReviewScreen
import com.ammar.aiscanner.ui.screens.SaveScreen
import com.ammar.aiscanner.ui.screens.SettingsScreen

private object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val REVIEW = "review/{id}"
    const val SAVE = "save/{id}"
    const val DOC = "doc/{id}"
}

/**
 * Workflow:
 * 1 Start (splash, onboarding, home) -> 2 Capture (camera / photos / PDF)
 * -> 3 AI enhance (ML Kit scanner) -> 4 AI understand (OCR + classify)
 * -> 5 Review & edit -> "Looks good?" (no: rescan) -> 6 Save & share.
 */
@Composable
fun AppRoot(vm: AppViewModel = viewModel()) {
    val nav = rememberNavController()
    val processing by vm.processing.collectAsStateWithLifecycle()
    val start = remember { if (vm.prefs.onboarded) Routes.HOME else Routes.ONBOARDING }

    NavHost(navController = nav, startDestination = start) {
        composable(Routes.ONBOARDING) {
            OnboardingScreen(onDone = {
                vm.prefs.onboarded = true
                nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
            })
        }
        composable(Routes.HOME) {
            HomeScreen(
                vm = vm,
                openDoc = { id -> nav.navigate("doc/$id") },
                openReview = { id -> nav.navigate("review/$id") },
                openSettings = { nav.navigate(Routes.SETTINGS) }
            )
        }
        composable(Routes.REVIEW) { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            ReviewScreen(
                vm = vm,
                id = id,
                onBack = { nav.popBackStack() },
                onLooksGood = { nav.navigate("save/$id") }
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
        composable(Routes.SETTINGS) {
            SettingsScreen(vm = vm, onBack = { nav.popBackStack() })
        }
    }

    processing?.let { ProcessingDialog(it) }
}
