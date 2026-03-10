package com.auralis.app.di

import com.auralis.app.download.DownloadWorker
import com.auralis.app.download.Downloader
import com.auralis.app.download.db.DownloadDatabase
import com.auralis.app.extensions.ExtensionLoader
import com.auralis.app.playback.PlayerService
import com.auralis.app.playback.PlayerState
import com.auralis.app.ui.common.SnackBarHandler
import com.auralis.app.ui.common.UiViewModel
import com.auralis.app.ui.download.DownloadViewModel
import com.auralis.app.ui.extensions.ExtensionInfoViewModel
import com.auralis.app.ui.extensions.ExtensionsViewModel
import com.auralis.app.ui.extensions.add.AddViewModel
import com.auralis.app.ui.extensions.login.LoginUserListViewModel
import com.auralis.app.ui.extensions.login.LoginViewModel
import com.auralis.app.ui.feed.FeedViewModel
import com.auralis.app.ui.main.search.SearchViewModel
import com.auralis.app.ui.media.MediaViewModel
import com.auralis.app.ui.player.PlayerViewModel
import com.auralis.app.ui.player.more.info.TrackInfoViewModel
import com.auralis.app.ui.player.more.lyrics.LyricsViewModel
import com.auralis.app.ui.playlist.create.CreatePlaylistViewModel
import com.auralis.app.ui.playlist.delete.DeletePlaylistViewModel
import com.auralis.app.ui.playlist.edit.EditPlaylistViewModel
import com.auralis.app.ui.playlist.save.SaveToPlaylistViewModel
import com.auralis.app.utils.ContextUtils.getSettings
import org.koin.android.ext.koin.androidApplication
import org.koin.androidx.workmanager.dsl.workerOf
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

object DI {

    private val baseModule = module {
        single { androidApplication().getSettings() }
        singleOf(::App)
    }

    private val extensionModule = module {
        includes(baseModule)
        singleOf(::ExtensionLoader)
    }

    private val downloadModule = module {
        includes(extensionModule)
        singleOf(DownloadDatabase::create)
        singleOf(::Downloader)
        workerOf(::DownloadWorker)
    }

    private val playerModule = module {
        includes(extensionModule)
        singleOf(PlayerService::getCache)
        single { PlayerState() }
    }

    private val uiModules = module {
        singleOf(::SnackBarHandler)
        viewModelOf(::UiViewModel)

        viewModelOf(::PlayerViewModel)
        viewModelOf(::LyricsViewModel)
        viewModelOf(::TrackInfoViewModel)

        viewModelOf(::ExtensionsViewModel)
        viewModelOf(::ExtensionInfoViewModel)
        viewModelOf(::LoginUserListViewModel)
        viewModelOf(::AddViewModel)
        viewModelOf(::LoginViewModel)

        viewModelOf(::FeedViewModel)
        viewModelOf(::SearchViewModel)
        viewModelOf(::MediaViewModel)

        viewModelOf(::CreatePlaylistViewModel)
        viewModelOf(::DeletePlaylistViewModel)
        viewModelOf(::SaveToPlaylistViewModel)
        viewModelOf(::EditPlaylistViewModel)

        viewModelOf(::DownloadViewModel)
    }

    val appModule = module {
        includes(baseModule)
        includes(extensionModule)
        includes(playerModule)
        includes(downloadModule)
        includes(uiModules)
    }
}