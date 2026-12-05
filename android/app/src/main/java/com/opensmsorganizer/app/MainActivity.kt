package com.opensmsorganizer.app

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateOf
import com.opensmsorganizer.app.telephony.DefaultSmsRoleHelper
import com.opensmsorganizer.app.ui.MainViewModel
import com.opensmsorganizer.app.ui.SiftSmsRoot
import com.opensmsorganizer.app.ui.SmsOrganizer2Theme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val deepLinkAddress = mutableStateOf<String?>(null)

    private val defaultSmsRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (DefaultSmsRoleHelper.isDefaultSmsApp(this)) {
            requestRuntimePermissions(includeSms = false)
        }
        viewModel.refreshState()
    }

    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshState()
    }

    private val exportXmlLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/xml")
    ) { uri ->
        if (uri != null) viewModel.exportBackupXml(uri)
    }

    private val importXmlLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importBackupXml(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)

        if (DefaultSmsRoleHelper.isDefaultSmsApp(this)) {
            requestRuntimePermissions(includeSms = false)
        } else {
            // Request Default SMS role first; Android automatically grants SMS permissions
            // when ROLE_SMS is held and avoids Android 14/15 restricted-setting auto-denial.
            requestDefaultSmsRole()
        }

        setContent {
            SmsOrganizer2Theme {
                SiftSmsRoot(
                    viewModel = viewModel,
                    initialAddress = deepLinkAddress.value,
                    onRequestDefaultSms = { requestDefaultSmsRole() },
                    onOpenAppSettings = { openAppInfoSettings() },
                    onBackupToDriveClick = {
                        viewModel.prepareDriveBackup { uri -> launchSaveToGoogleDrive(uri) }
                    },
                    onExportXmlClick = {
                        val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                        exportXmlLauncher.launch("opensms-organizer-backup-$stamp.xml")
                    },
                    onImportXmlClick = {
                        // Include */* because Google Drive sometimes serves XML backups as octet-stream
                        importXmlLauncher.launch(arrayOf("text/xml", "application/xml", "*/*"))
                    }
                )
            }
        }
    }

    private fun launchSaveToGoogleDrive(uri: Uri) {
        val driveIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/xml"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "OpenSMS Organizer Backup")
            clipData = ClipData.newRawUri("OpenSMS Organizer Backup", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            setPackage("com.google.android.apps.docs")
        }
        try {
            startActivity(driveIntent)
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "application/xml"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "OpenSMS Organizer Backup")
                clipData = ClipData.newRawUri("OpenSMS Organizer Backup", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(fallback, "Backup SMS to Google Drive"))
        }
    }

    private fun openAppInfoSettings() {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null)
            )
        )
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshIfNeeded()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val fromNotif = intent?.getStringExtra("open_address")
        if (!fromNotif.isNullOrBlank()) {
            deepLinkAddress.value = fromNotif
            return
        }
        val scheme = intent?.data?.scheme
        if (scheme in listOf("sms", "smsto", "mms", "mmsto")) {
            val addr = intent?.data?.schemeSpecificPart?.substringBefore('?')?.trim()
            if (!addr.isNullOrBlank()) {
                deepLinkAddress.value = addr
            }
        }
    }

    private fun requestDefaultSmsRole() {
        val roleIntent = DefaultSmsRoleHelper.createRequestDefaultSmsIntent(this)
        if (roleIntent != null) {
            defaultSmsRoleLauncher.launch(roleIntent)
        } else {
            requestRuntimePermissions(includeSms = true)
        }
    }

    private fun requestRuntimePermissions(includeSms: Boolean) {
        val required = buildList {
            if (includeSms) {
                add(Manifest.permission.READ_SMS)
                add(Manifest.permission.RECEIVE_SMS)
                add(Manifest.permission.SEND_SMS)
            }
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        permissionsLauncher.launch(required)
    }
}
