package to.kryo.hold

import android.graphics.PixelFormat
import android.view.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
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
    private var chosen=false
    fun show(select:(Boolean)->Unit):Boolean{
        fun choose(chat:Boolean){
            if(chosen)return
            chosen=true
            select(chat)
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
                        LimitMenu(gate,{choose(true)},{choose(false)})
                    }
                }
            }
            wm.addView(view,WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,PixelFormat.OPAQUE))
            view.requestFocus()
            true
        }.getOrElse{close();false}
    }
    fun close(){
        if(view.parent!=null)runCatching{wm.removeViewImmediate(view)}
        view.disposeComposition()
        if(lifecycle.currentState>=Lifecycle.State.CREATED)lifecycle.currentState=Lifecycle.State.DESTROYED
    }
}
