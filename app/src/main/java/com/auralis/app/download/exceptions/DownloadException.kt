package com.auralis.app.download.exceptions

import com.auralis.app.download.db.models.DownloadEntity
import com.auralis.app.download.db.models.TaskType

data class DownloadException(
    val type: TaskType,
    val downloadEntity: DownloadEntity,
    override val cause: Throwable
) : Exception()