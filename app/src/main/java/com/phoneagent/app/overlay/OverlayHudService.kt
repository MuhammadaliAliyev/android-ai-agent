package com.phoneagent.app.overlay

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.phoneagent.app.R
import com.phoneagent.app.safety.SafetyGuardrail
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class OverlayHudService : Service() {

    @Inject lateinit var safetyGuardrail: SafetyGuardrail

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var windowManager: WindowManager
    private var rootView: LinearLayout? = null
    private lateinit var statusText: TextView
    private lateinit var confirmRow: LinearLayout

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        setupOverlayView()
        observeState()
    }

    private fun setupOverlayView() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 18, 28, 18)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E61A1C1E"))
                cornerRadius = 48f
            }
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        statusText = TextView(this).apply {
            text = getString(R.string.status_idle)
            setTextColor(Color.WHITE)
            textSize = 14f
            setPadding(0, 0, 24, 0)
        }

        val stopButton = Button(this).apply {
            text = getString(R.string.btn_emergency_stop)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#D32F2F"))
            textSize = 12f
            setOnClickListener {
                onEmergencyStop?.invoke()
                safetyGuardrail.resolve(false)
                statusFlow.value = "Stopped"
            }
        }

        topRow.addView(statusText)
        topRow.addView(stopButton)
        container.addView(topRow)

        confirmRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            setPadding(0, 12, 0, 0)
        }

        val confirmBtn = Button(this).apply {
            text = getString(R.string.btn_confirm)
            setOnClickListener { safetyGuardrail.resolve(true) }
        }
        val cancelBtn = Button(this).apply {
            text = getString(R.string.btn_cancel)
            setOnClickListener { safetyGuardrail.resolve(false) }
        }
        confirmRow.addView(confirmBtn)
        confirmRow.addView(cancelBtn)
        container.addView(confirmRow)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 120
        }

        rootView = container
        windowManager.addView(container, params)
    }

    private fun observeState() {
        scope.launch {
            statusFlow.collect { statusText.text = it }
        }
        scope.launch {
            safetyGuardrail.pendingConfirmation.collect { pending ->
                if (pending != null) {
                    statusText.text = "Confirm: ${pending.actionDescription}"
                    confirmRow.visibility = View.VISIBLE
                } else {
                    confirmRow.visibility = View.GONE
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
        rootView?.let { windowManager.removeView(it) }
    }

    companion object {
        val statusFlow = MutableStateFlow("Idle")
        var onEmergencyStop: (() -> Unit)? = null
    }
}
