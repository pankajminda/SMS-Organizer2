package com.siftsms.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateOf
import com.siftsms.app.telephony.DefaultSmsRoleHelper
import com.siftsms.app.ui.MainViewModel
import com.siftsms.app.ui.SiftSmsRoot
import com.siftsms.app.ui.SmsOrganizer2Theme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val deepLinkAddress = mutableStateOf<String?>(null)

    private val defaultSmsRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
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
        requestRuntimePermissions()

        setContent {
            SmsOrganizer2Theme {
                SiftSmsRoot(
                    viewModel = viewModel,
                    initialAddress = deepLinkAddress.value,
                    onRequestDefaultSms = { requestDefaultSmsRole() },
                    onExportXmlClick = { exportXmlLauncher.launch("sms-organizer2-backup.xml") },
                    onImportXmlClick = { importXmlLauncher.launch(arrayOf("text/xml", "application/xml")) }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshState()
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
        }
    }

    private fun requestRuntimePermissions() {
        val required = buildList {
            add(Manifest.permission.READ_SMS)
            add(Manifest.permission.RECEIVE_SMS)
            add(Manifest.permission.SEND_SMS)
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        permissionsLauncher.launch(required)
    }
}
