private fun queryTodaysIzzyVideos(context: Context, daysAgo: Int = 0): List<GalleryMedia> {
    val day = java.util.Calendar.getInstance().apply {
        add(java.util.Calendar.DAY_OF_YEAR, -daysAgo)
        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }
    val startSeconds = day.timeInMillis / 1000L
    day.add(java.util.Calendar.DAY_OF_YEAR, 1)
    val endSeconds = day.timeInMillis / 1000L
    val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    val projection = arrayOf(
        MediaStore.Video.Media._ID,
        MediaStore.Video.Media.DISPLAY_NAME,
        MediaStore.Video.Media.MIME_TYPE,
        MediaStore.Video.Media.DATE_ADDED,
        MediaStore.Video.Media.DURATION,
        MediaStore.Video.Media.WIDTH,
        MediaStore.Video.Media.HEIGHT,
        MediaStore.MediaColumns.ORIENTATION
    )
    val result = mutableListOf<GalleryMedia>()
    listOf("DCIM/Izzy Cam/VLOG/", "DCIM/Izzy Cam/Portrait/", "DCIM/Izzy Cam/Landscape/").forEach { folder ->
        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            "${MediaStore.Video.Media.RELATIVE_PATH} = ? AND ${MediaStore.Video.Media.DATE_ADDED} >= ? AND ${MediaStore.Video.Media.DATE_ADDED} < ?"
        else "${MediaStore.Video.Media.DATA} LIKE ? AND ${MediaStore.Video.Media.DATE_ADDED} >= ? AND ${MediaStore.Video.Media.DATE_ADDED} < ?"
        val path = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) folder else
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), folder.removePrefix("DCIM/").trimEnd('/') + "/%").absolutePath
        val args = arrayOf(path, startSeconds.toString(), endSeconds.toString())
        runCatching {
            context.contentResolver.query(collection, projection, selection, args, "${MediaStore.Video.Media.DATE_ADDED} ASC")?.use { c ->
                val id = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val name = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val mime = c.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val date = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val duration = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val width = c.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val height = c.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                val orientation = c.getColumnIndex(MediaStore.MediaColumns.ORIENTATION)
                while (c.moveToNext()) {
                    val uri = Uri.withAppendedPath(collection, c.getLong(id).toString())
                    // The dedicated folders are authoritative. Legacy VLOG orientation
                    // comes from MediaStore's indexed dimensions/orientation metadata;
                    // avoid opening every video through MediaMetadataRetriever at startup.
                    val isLandscape = when (folder) {
                        "DCIM/Izzy Cam/Portrait/" -> false
                        "DCIM/Izzy Cam/Landscape/" -> true
                        else -> {
                            val w = if (width >= 0 && !c.isNull(width)) c.getInt(width) else 0
                            val h = if (height >= 0 && !c.isNull(height)) c.getInt(height) else 0
                            val rotation = if (orientation >= 0 && !c.isNull(orientation)) c.getInt(orientation) else 0
                            if (rotation == 90 || rotation == 270) h > w else w > h
                        }
                    }
                    result.add(
                        GalleryMedia(
                            uri,
                            c.getString(mime) ?: "video/mp4",
                            c.getString(name) ?: "Clip",
                            c.getLong(date),
                            c.getLong(duration).coerceAtLeast(0L),
                            isLandscape
                        )
                    )
                }
            }
        }
    }
    return result.distinctBy { it.uri.toString() }.sortedBy { it.dateAdded }
}