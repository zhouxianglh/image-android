package com.zhouxianglh.gallery.ui.components

import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/** True when the app may rename files on shared storage directly. */
fun hasAllFilesAccess(): Boolean = Environment.isExternalStorageManager()

/**
 * Explains why moving files needs "All files access" and takes the user to the
 * system screen where it is granted. [onGranted] fires once the permission is
 * actually held, so the caller can continue with the move.
 */
@Composable
fun AllFilesAccessDialog(
    onDismiss: () -> Unit,
    onGranted: () -> Unit,
) {
    val context = LocalContext.current

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (hasAllFilesAccess()) onGranted() else onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("需要「所有文件访问权限」") },
        text = {
            Text(
                "移动文件需要直接改名手机存储里的文件。授权后点一下相册就能完成移动，" +
                    "不会再弹出删除确认。"
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val direct = Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:${context.packageName}"),
                )
                val fallback = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                )
                val launched = runCatching { launcher.launch(direct) }.isSuccess
                if (!launched) runCatching { launcher.launch(fallback) }
            }) { Text("去授权") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
