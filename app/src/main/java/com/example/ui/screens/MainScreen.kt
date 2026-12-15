package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.entity.Team
import com.example.data.local.entity.Tournament
import com.example.ui.components.OnboardingDialog
import com.example.ui.viewmodel.MatchViewModel
import com.example.ui.viewmodel.SettingsViewModel
import com.example.ui.viewmodel.TeamViewModel
import com.example.ui.viewmodel.TournamentViewModel
import kotlinx.coroutines.launch

sealed class AppDestination {
    object Main : AppDestination()
    data class TournamentDetail(val tournamentId: Long) : AppDestination()
    data class TeamDetail(val teamId: Long) : AppDestination()
    data class MatchLive(val matchId: Long) : AppDestination()
    data class ChampionStudio(
        val tournament: Tournament,
        val championTeam: Team
    ) : AppDestination()
}

@Composable
fun MainScreen(
    tournamentViewModel: TournamentViewModel,
    teamViewModel: TeamViewModel,
    matchViewModel: MatchViewModel,
    settingsViewModel: SettingsViewModel,
    initialMatchId: Long? = null,
    onInitialMatchHandled: () -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val pagerState = rememberPagerState(pageCount = { 4 })
    val scope = rememberCoroutineScope()

    LaunchedEffect(pagerState.currentPage) {
        selectedTab = pagerState.currentPage
    }

    var currentDestination by remember {
        mutableStateOf<AppDestination>(
            if (initialMatchId != null && initialMatchId > 0) AppDestination.MatchLive(initialMatchId)
            else AppDestination.Main
        )
    }

    LaunchedEffect(initialMatchId) {
        if (initialMatchId != null && initialMatchId > 0) {
            currentDestination = AppDestination.MatchLive(initialMatchId)
            onInitialMatchHandled()
        }
    }

    val onboardingShown by settingsViewModel.onboardingShown.collectAsStateWithLifecycle()
    val isPowerSavingMode by settingsViewModel.isPowerSavingMode.collectAsStateWithLifecycle()
    val allTeams by teamViewModel.teams.collectAsStateWithLifecycle()

    if (!onboardingShown) {
        OnboardingDialog(
            onDismiss = { settingsViewModel.acceptOnboarding() }
        )
    }

    BackHandler(enabled = currentDestination !is AppDestination.Main) {
        currentDestination = AppDestination.Main
    }

    AnimatedContent(
        targetState = currentDestination,
        transitionSpec = {
            if (isPowerSavingMode) {
                fadeIn(animationSpec = tween(110)) togetherWith fadeOut(animationSpec = tween(90))
            } else if (targetState is AppDestination.Main) {
                (slideInHorizontally(
                    initialOffsetX = { -it / 5 },
                    animationSpec = tween(260, easing = FastOutSlowInEasing)
                ) + fadeIn(tween(240))) togetherWith
                    (slideOutHorizontally(
                        targetOffsetX = { it / 4 },
                        animationSpec = tween(220, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(180)))
            } else {
                (slideInHorizontally(
                    initialOffsetX = { it / 4 },
                    animationSpec = tween(280, easing = FastOutSlowInEasing)
                ) + fadeIn(tween(240)) + scaleIn(
                    initialScale = 0.97f,
                    animationSpec = tween(280, easing = FastOutSlowInEasing)
                )) togetherWith
                    (slideOutHorizontally(
                        targetOffsetX = { -it / 6 },
                        animationSpec = tween(220, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(180)))
            }
        },
        label = "AppDestinationTransition"
    ) { dest ->
        when (dest) {
            is AppDestination.Main -> {
                Scaffold(
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                    shape = RoundedCornerShape(26.dp)
                                ),
                            shape = RoundedCornerShape(26.dp),
                            tonalElevation = 6.dp,
                            shadowElevation = 10.dp,
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            NavigationBar(
                                containerColor = Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.primary,
                                tonalElevation = 0.dp,
                                windowInsets = WindowInsets(0, 0, 0, 0)
                            ) {
                                val navItemColors = NavigationBarItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                NavigationBarItem(
                                    selected = selectedTab == 0,
                                    onClick = {
                                        selectedTab = 0
                                        scope.launch {
                                            if (isPowerSavingMode) pagerState.scrollToPage(0)
                                            else pagerState.animateScrollToPage(0)
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selectedTab == 0) Icons.Filled.EmojiEvents else Icons.Outlined.EmojiEvents,
                                            contentDescription = "Torneos"
                                        )
                                    },
                                    label = {
                                        Text(
                                            "Torneos",
                                            fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag("tab_tournaments"),
                                    colors = navItemColors
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 1,
                                    onClick = {
                                        selectedTab = 1
                                        scope.launch {
                                            if (isPowerSavingMode) pagerState.scrollToPage(1)
                                            else pagerState.animateScrollToPage(1)
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selectedTab == 1) Icons.Filled.Shield else Icons.Outlined.Shield,
                                            contentDescription = "Equipos"
                                        )
                                    },
                                    label = {
                                        Text(
                                            "Equipos",
                                            fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag("tab_teams"),
                                    colors = navItemColors
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 2,
                                    onClick = {
                                        selectedTab = 2
                                        scope.launch {
                                            if (isPowerSavingMode) pagerState.scrollToPage(2)
                                            else pagerState.animateScrollToPage(2)
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selectedTab == 2) Icons.Filled.SportsSoccer else Icons.Outlined.SportsSoccer,
                                            contentDescription = "Partidos"
                                        )
                                    },
                                    label = {
                                        Text(
                                            "Partidos",
                                            fontWeight = if (selectedTab == 2) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag("tab_matches"),
                                    colors = navItemColors
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 3,
                                    onClick = {
                                        selectedTab = 3
                                        scope.launch {
                                            if (isPowerSavingMode) pagerState.scrollToPage(3)
                                            else pagerState.animateScrollToPage(3)
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selectedTab == 3) Icons.Filled.Settings else Icons.Outlined.Settings,
                                            contentDescription = "Ajustes"
                                        )
                                    },
                                    label = {
                                        Text(
                                            "Ajustes",
                                            fontWeight = if (selectedTab == 3) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag("tab_settings"),
                                    colors = navItemColors
                                )
                            }
                        }
                    }
                ) { padding ->
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                    ) { page ->
                        when (page) {
                            0 -> TournamentsScreen(
                                viewModel = tournamentViewModel,
                                onTournamentClick = { tId ->
                                    currentDestination = AppDestination.TournamentDetail(tId)
                                }
                            )
                            1 -> TeamsScreen(
                                viewModel = teamViewModel,
                                onTeamClick = { teamId ->
                                    currentDestination = AppDestination.TeamDetail(teamId)
                                }
                            )
                            2 -> MatchesScreen(
                                viewModel = matchViewModel,
                                allTeams = allTeams,
                                onMatchClick = { matchId ->
                                    currentDestination = AppDestination.MatchLive(matchId)
                                }
                            )
                            3 -> SettingsScreen(
                                viewModel = settingsViewModel
                            )
                        }
                    }
                }
            }

            is AppDestination.TournamentDetail -> {
                TournamentDetailScreen(
                    tournamentId = dest.tournamentId,
                    viewModel = tournamentViewModel,
                    onBack = { currentDestination = AppDestination.Main },
                    onMatchClick = { mId -> currentDestination = AppDestination.MatchLive(mId) },
                    onOpenChampionStudio = { champTeam ->
                        val tournaments = tournamentViewModel.tournaments.value
                        val tournament = tournaments.firstOrNull { it.id == dest.tournamentId }
                        if (tournament != null) {
                            currentDestination = AppDestination.ChampionStudio(tournament, champTeam)
                        }
                    }
                )
            }

            is AppDestination.TeamDetail -> {
                TeamDetailScreen(
                    teamId = dest.teamId,
                    viewModel = teamViewModel,
                    onBack = { currentDestination = AppDestination.Main }
                )
            }

            is AppDestination.MatchLive -> {
                MatchLiveSheetScreen(
                    matchId = dest.matchId,
                    viewModel = matchViewModel,
                    onBack = { tournamentId ->
                        if (tournamentId != null && tournamentId > 0) {
                            currentDestination = AppDestination.TournamentDetail(tournamentId)
                        } else {
                            currentDestination = AppDestination.Main
                        }
                    }
                )
            }

            is AppDestination.ChampionStudio -> {
                ChampionPhotoStudioScreen(
                    tournament = dest.tournament,
                    championTeam = dest.championTeam,
                    onBack = { currentDestination = AppDestination.Main }
                )
            }
        }
    }
}
