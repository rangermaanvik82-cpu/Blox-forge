package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.data.BloxForgeRepository
import com.example.data.attemptAutoSignIn
import com.example.data.authStateFlow
import com.example.viewmodel.HubViewModel
import com.example.viewmodel.PlayViewModel
import com.example.viewmodel.StudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

object Routes {
    const val DISCOVER = "discover"
    const val LOBBY = "lobby"
    const val STUDIO_HUB = "studio_hub"
    const val PROFILE = "profile"
    const val EDITOR = "editor/{worldId}?template={templateId}"
    const val PLAY = "play/{roomId}/{gameId}"

    fun editor(worldId: String, templateId: String? = null): String =
        if (templateId != null) "editor/$worldId?template=$templateId" else "editor/$worldId"

    fun play(roomId: String, gameId: String): String = "play/$roomId/$gameId"
}

private data class TopTab(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
    val tag: String
)

@Composable
fun AppNavigation() {
    val context = LocalContext.current
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    LaunchedEffect(Unit) {
        if (auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = CredentialManager.create(context),
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = this
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        val uid = user.uid
        val defaultName = user.displayName ?: "BloxBuilder"
        key(uid) {
            AuthenticatedShell(currentUserId = uid, defaultDisplayName = defaultName)
        }
    }
}

@Composable
private fun AuthenticatedShell(
    currentUserId: String,
    defaultDisplayName: String
) {
    val hubViewModel: HubViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                HubViewModel(BloxForgeRepository(db), currentUserId, defaultDisplayName)
            }
        }
    )

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.DISCOVER

    val profile by hubViewModel.userProfile.collectAsStateWithLifecycle()
    val publishedWorldsState by hubViewModel.publishedWorldsState.collectAsStateWithLifecycle()
    val myWorldsState by hubViewModel.myWorldsState.collectAsStateWithLifecycle()
    val publicRoomsState by hubViewModel.publicRoomsState.collectAsStateWithLifecycle()
    val globalChatState by hubViewModel.globalChatState.collectAsStateWithLifecycle()
    val isMatching by hubViewModel.isMatching.collectAsStateWithLifecycle()
    val actionError by hubViewModel.actionError.collectAsStateWithLifecycle()
    val actionMessage by hubViewModel.actionMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionError, actionMessage) {
        val msg = actionError ?: actionMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            hubViewModel.clearFeedback()
        }
    }

    val tabs = remember {
        listOf(
            TopTab(Routes.DISCOVER, R.string.nav_discover, Icons.Default.Explore, "tab_discover"),
            TopTab(Routes.LOBBY, R.string.nav_lobby, Icons.Default.Groups, "tab_lobby"),
            TopTab(Routes.STUDIO_HUB, R.string.nav_studio, Icons.Default.Construction, "tab_studio"),
            TopTab(Routes.PROFILE, R.string.nav_avatar, Icons.Default.Person, "tab_profile")
        )
    }

    val showChrome = currentRoute in tabs.map { it.route }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = if (showChrome) WindowInsets.safeDrawing else WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showChrome && !useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        for (tab in tabs) {
                            NavigationBarItem(
                                selected = currentRoute == tab.route,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(Routes.DISCOVER) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes)) },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (showChrome && useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        for (tab in tabs) {
                            NavigationRailItem(
                                selected = currentRoute == tab.route,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(Routes.DISCOVER) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes)) },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.DISCOVER
                    ) {
                        composable(Routes.DISCOVER) {
                            DiscoverScreen(
                                profile = profile,
                                publishedWorldsState = publishedWorldsState,
                                publicRoomsState = publicRoomsState,
                                globalChatState = globalChatState,
                                isMatching = isMatching,
                                onQuickPlayBuiltIn = { game ->
                                    hubViewModel.quickMatch(game.id, game.title, game.genre.label, game.maxPlayers) { room ->
                                        navController.navigate(Routes.play(room.id, room.gameId))
                                    }
                                },
                                onQuickPlayCommunity = { world ->
                                    hubViewModel.quickMatch(world.id, world.title, world.genre, world.maxPlayers.toInt()) { room ->
                                        navController.navigate(Routes.play(room.id, room.gameId))
                                    }
                                },
                                onLikeWorld = { hubViewModel.likeWorld(it) },
                                onSendGlobalChat = { hubViewModel.sendGlobalChat(it) }
                            )
                        }

                        composable(Routes.LOBBY) {
                            LobbyScreen(
                                publicRoomsState = publicRoomsState,
                                publishedWorldsState = publishedWorldsState,
                                isMatching = isMatching,
                                onQuickMatch = { gameId, title, genre, maxP ->
                                    hubViewModel.quickMatch(gameId, title, genre, maxP) { room ->
                                        navController.navigate(Routes.play(room.id, room.gameId))
                                    }
                                },
                                onCreateRoom = { gameId, title, genre, maxP, listed ->
                                    hubViewModel.createCustomRoom(gameId, title, genre, maxP, listed) { room ->
                                        navController.navigate(Routes.play(room.id, room.gameId))
                                    }
                                },
                                onJoinByCode = { code ->
                                    hubViewModel.joinRoomByCode(code) { room ->
                                        navController.navigate(Routes.play(room.id, room.gameId))
                                    }
                                },
                                onJoinRoomId = { roomId ->
                                    hubViewModel.joinRoomById(roomId) { room ->
                                        navController.navigate(Routes.play(room.id, room.gameId))
                                    }
                                }
                            )
                        }

                        composable(Routes.STUDIO_HUB) {
                            StudioHubScreen(
                                myWorldsState = myWorldsState,
                                onCreateFromTemplate = { tpl ->
                                    navController.navigate(Routes.editor("new", tpl.id))
                                },
                                onEditWorld = { worldId ->
                                    navController.navigate(Routes.editor(worldId))
                                },
                                onPlayWorld = { world ->
                                    hubViewModel.quickMatch(world.id, world.title, world.genre, world.maxPlayers.toInt()) { room ->
                                        navController.navigate(Routes.play(room.id, room.gameId))
                                    }
                                },
                                onDeleteWorld = { hubViewModel.deleteWorld(it) }
                            )
                        }

                        composable(Routes.PROFILE) {
                            ProfileScreen(
                                profile = profile,
                                onSaveAvatar = { name, head, torso, leg, acc ->
                                    hubViewModel.updateAvatar(name, head, torso, leg, acc)
                                }
                            )
                        }

                        composable(
                            route = Routes.EDITOR,
                            arguments = listOf(
                                navArgument("worldId") { type = NavType.StringType },
                                navArgument("templateId") { type = NavType.StringType; nullable = true; defaultValue = null }
                            )
                        ) { entry ->
                            val worldId = entry.arguments?.getString("worldId") ?: "new"
                            val templateId = entry.arguments?.getString("templateId")
                            val studioVm: StudioViewModel = viewModel(
                                key = "${currentUserId}_${worldId}_${templateId ?: ""}",
                                factory = viewModelFactory {
                                    initializer {
                                        val app = checkNotNull(this[APPLICATION_KEY])
                                        val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                                        StudioViewModel(BloxForgeRepository(db), currentUserId, worldId, templateId)
                                    }
                                }
                            )
                            VoxelEditorScreen(
                                viewModel = studioVm,
                                profile = profile,
                                onBack = { navController.popBackStack() },
                                onTestPlayWorld = { savedId, title, genre, maxP ->
                                    hubViewModel.createCustomRoom(savedId, title, genre, maxP, listedInHub = true) { room ->
                                        navController.navigate(Routes.play(room.id, room.gameId))
                                    }
                                }
                            )
                        }

                        composable(
                            route = Routes.PLAY,
                            arguments = listOf(
                                navArgument("roomId") { type = NavType.StringType },
                                navArgument("gameId") { type = NavType.StringType }
                            )
                        ) { entry ->
                            val roomId = entry.arguments?.getString("roomId") ?: ""
                            val gameId = entry.arguments?.getString("gameId") ?: ""
                            val playVm: PlayViewModel = viewModel(
                                key = "${currentUserId}_$roomId",
                                factory = viewModelFactory {
                                    initializer {
                                        val app = checkNotNull(this[APPLICATION_KEY])
                                        val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                                        PlayViewModel(BloxForgeRepository(db), currentUserId, roomId, gameId)
                                    }
                                }
                            )
                            PlayGameScreen(
                                viewModel = playVm,
                                profile = profile,
                                onExitMatch = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
