package to.kryo.hold

import android.graphics.PixelFormat
import android.view.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.*
import androidx.savedstate.*

/** Keep the player in its own task until the user actually chooses Check in. */
class LimitWindow(private val service:Guard,val gate:Gate):SavedStateRegistryOwner {
    override val lifecycle=LifecycleRegistry(this)
    private val saved=SavedStateRegistryController.create(this)
    override val savedStateRegistry get()=saved.savedStateRegistry
    private val wm=service.getSystemService(WindowManager::class.java)
    private val view=ComposeView(service)
    private var unregisterBack:(()->Unit)?=null
    private var chosen=false
    private var bye by mutableStateOf(false)
    fun show(select:(Boolean)->Unit):Boolean{
        fun choose(chat:Boolean){
            if(chosen)return
            chosen=true
            bye=!chat
            if(chat)select(true)
        }
        return runCatching{
            saved.performRestore(null)
            lifecycle.currentState=Lifecycle.State.RESUMED
            view.setViewTreeLifecycleOwner(this)
            view.setViewTreeSavedStateRegistryOwner(this)
            view.isFocusableInTouchMode=true
            view.setOnKeyListener{_,code,event->
                if(code!=KeyEvent.KEYCODE_BACK)false else{
                    if(event.action==KeyEvent.ACTION_UP)choose(false)
                    true
                }
            }
            view.setContent{
                val dark=when(Store.s.theme){"Dark"->true;"Light"->false;else->isSystemInDarkTheme()}
                HoldTheme(dark){
                    Box(Modifier.fillMaxSize().background(bg).safeDrawingPadding()){
                        WaveHost(if(bye)"Bye" else "Menu",{null},{}){page->
                            if(page=="Menu")LimitMenu(gate,{choose(true)},{choose(false)}){service.check()}
                            else Box(Modifier.fillMaxSize().background(bg)){
                                LaunchedEffect(Unit){
                                    // Start timing only once the goodbye page is actually drawn.
                                    withFrameNanos{}
                                    kotlinx.coroutines.delay(if(Store.s.reduced)300 else 1920)
                                    if(bye && view.isAttachedToWindow)select(false)
                                }
                                Box(Modifier.align(Alignment.Center).padding(24.dp)){TypeLine("See you later. Or not. (Better.)",24,290,510)}
                                Box(Modifier.align(Alignment.BottomEnd).padding(23.dp)){Telly("wave",76)}
                            }
                        }
                    }
                }
            }
            wm.addView(view,WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,PixelFormat.OPAQUE))
            view.requestFocus()
            if(android.os.Build.VERSION.SDK_INT>=33){
                view.findOnBackInvokedDispatcher()?.let{dispatcher->
                    val callback=android.window.OnBackInvokedCallback{choose(false)}
                    dispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY,callback)
                    unregisterBack={dispatcher.unregisterOnBackInvokedCallback(callback)}
                }
            }
            true
        }.getOrElse{close();false}
    }
    fun close(){
        unregisterBack?.invoke()
        unregisterBack=null
        if(view.parent!=null)runCatching{wm.removeViewImmediate(view)}
        view.disposeComposition()
        if(lifecycle.currentState>=Lifecycle.State.CREATED)lifecycle.currentState=Lifecycle.State.DESTROYED
    }
}
