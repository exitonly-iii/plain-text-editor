package com.example.plaintexteditor

import android.app.Application
import android.content.Context
import com.example.plaintexteditor.data.draft.DraftStore
import com.example.plaintexteditor.data.repository.FileRepository
import com.example.plaintexteditor.data.settings.SettingsStore
import com.example.plaintexteditor.data.workspace.WorkspaceStore
import java.io.File

/**
 * 应用入口（在 AndroidManifest.xml 里用 android:name=".PlainTextEditorApp" 挂上）。
 *
 * 它只做一件事：把“仓库”做成全应用唯一的实例，放在这里等别人来取。
 * 下一阶段的界面只要这样就能拿到：
 * ```
 * val app = PlainTextEditorApp.from(context)
 * val items = app.fileRepository.list(currentPath)
 * ```
 */
class PlainTextEditorApp : Application() {

    /** 文件仓库：所有文件的读写都走它（根目录就是应用私有目录 filesDir） */
    val fileRepository: FileRepository by lazy {
        FileRepository(rootDirectory = filesDir)
    }

    /** 工作区存储：记住“我关心哪些目录/文件” */
    val workspaceStore: WorkspaceStore by lazy {
        WorkspaceStore(context = this)
    }

    /** 草稿存储：把“还没保存的内容”写进私有目录的 drafts 子里（不放在缓存目录，避免被系统清理） */
    val draftStore: DraftStore by lazy {
        DraftStore(
            draftDirectory = File(filesDir, "drafts"),
            legacyDirectory = File(cacheDir, "drafts"),
        )
    }

    /** 应用设置：当前行号开关、大文件阈值等 */
    val settingsStore: SettingsStore by lazy {
        SettingsStore(context = this)
    }

    companion object {
        /**
         * 从任何 Context 里拿到本应用实例。
         * 在 Android Studio 的“设计预览”里拿不到（返回 null），真机运行时一定拿得到。
         */
        fun from(context: Context): PlainTextEditorApp? =
            context.applicationContext as? PlainTextEditorApp
    }
}
