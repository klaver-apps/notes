package com.klaver.notes.desktop.main

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import java.awt.GraphicsConfiguration
import java.awt.GraphicsDevice
import java.awt.Point
import java.awt.Rectangle
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetContext
import java.awt.dnd.DropTargetDragEvent
import java.awt.dnd.DropTargetDropEvent
import java.awt.dnd.DropTargetEvent
import java.awt.geom.AffineTransform
import java.awt.image.ColorModel
import java.io.File
import java.lang.reflect.Proxy
import javax.swing.JComponent

/**
 * How a file manager drags files, as the window of the app receives them: the action the desktop
 * asks for (the "user action" of AWT) and the actions the source allows.
 */
internal enum class DragSource(val userAction: Int, val sourceActions: Int) {
    /**
     * Dolphin on Plasma Wayland, the app through XWayland (its default): KWin carries the drag to
     * the X window without the list of the actions (`XdndActionList`), AWT then takes "copy" and
     * the action of each position, "copy" from KWin.
     */
    DOLPHIN_WAYLAND(DnDConstants.ACTION_COPY, DnDConstants.ACTION_COPY),

    /** Dolphin in an X11 session (Qt's XDnD): copy, move and link, "move" by default. */
    DOLPHIN_X11(
        DnDConstants.ACTION_MOVE,
        DnDConstants.ACTION_COPY or DnDConstants.ACTION_MOVE or DnDConstants.ACTION_LINK,
    ),
}

/**
 * Files dragged from the desktop over the window of a test, by real AWT events
 * (`DropTargetDragEvent`, `DropTargetDropEvent`) given to the drop target that Compose puts on a
 * window (`AwtDragAndDropManager`, the code of the app's window, over the scene of the test). In
 * place of the peer of AWT (what the window answers the desktop: `XdndStatus` while the files are
 * over it, `XdndFinished` after the drop), [answer], [dropAction] and [dropSucceeded] keep the
 * answers, with the rules of AWT's own peer (`SunDropTargetContextPeer`): the answer is the action
 * asked unless the window rejects the drag. The data are those Dolphin offers (`text/uri-list`,
 * read by AWT as a list of files, and the text of the addresses).
 *
 * Nothing of the desktop is used: no window, no display, no clipboard (a component never shown).
 */
@OptIn(InternalComposeUiApi::class, ExperimentalTestApi::class)
internal class DesktopDrag(
    private val test: SkikoComposeUiTest,
    private val files: List<File>,
    private val source: DragSource,
) {
    /** What the window answered the last time the files moved: an action, 0 when it refuses. */
    var answer: Int = 0
        private set

    /** The action of the drop, as the window accepted it (0 before or when refused). */
    var dropAction: Int = 0
        private set

    /** Whether the window said the drop succeeded (`null` before the drop). */
    var dropSucceeded: Boolean? = null
        private set

    private val component =
        object : JComponent() {
            // The scale of AWT: 1, as the app's window through XWayland (the app scales itself)
            override fun getGraphicsConfiguration(): GraphicsConfiguration = UnscaledConfiguration
        }

    private val dropTarget: DropTarget
    private val context: DropTargetContext

    init {
        val manager =
            Class.forName("androidx.compose.ui.platform.AwtDragAndDropManager")
                .getConstructor(JComponent::class.java, Function0::class.java)
                .newInstance(component, { test.scene.rootDragAndDropNode })
        dropTarget = manager.javaClass.getMethod("getDropTarget").invoke(manager) as DropTarget
        context = dropTarget.dropTargetContext
        val peerType = Class.forName("java.awt.dnd.peer.DropTargetContextPeer")
        val peer =
            Proxy.newProxyInstance(javaClass.classLoader, arrayOf(peerType)) { _, method, args ->
                when (method.name) {
                    "setTargetActions" -> Unit
                    "getTargetActions" -> dropTarget.defaultActions
                    "getDropTarget" -> dropTarget
                    "getTransferDataFlavors" -> FLAVORS.toTypedArray()
                    "getTransferable" -> transferable
                    "isTransferableJVMLocal" -> false
                    "acceptDrag" -> answer = mapOperation(args[0] as Int)
                    "rejectDrag" -> answer = 0
                    "acceptDrop" -> {
                        val action = args[0] as Int
                        require(action != 0) { "invalid acceptDrop() action" }
                        dropAction = mapOperation(action and source.sourceActions)
                    }
                    "rejectDrop" -> {
                        dropAction = 0
                        dropSucceeded = false
                    }
                    "dropComplete" -> dropSucceeded = args[0] as Boolean
                    else -> error("Unexpected call: ${method.name}")
                }
            }
        DropTargetContext::class.java.getDeclaredField("dropTargetContextPeer").apply {
            isAccessible = true
            set(context, peer)
        }
    }

    private val transferable =
        object : Transferable {
            override fun getTransferDataFlavors(): Array<DataFlavor> = FLAVORS.toTypedArray()

            override fun isDataFlavorSupported(flavor: DataFlavor): Boolean = flavor in FLAVORS

            override fun getTransferData(flavor: DataFlavor): Any {
                val uris = files.joinToString("\r\n") { it.toURI().toString() }
                return when (flavor) {
                    DataFlavor.javaFileListFlavor -> files
                    URI_LIST -> uris
                    DataFlavor.stringFlavor -> uris
                    else -> throw UnsupportedFlavorException(flavor)
                }
            }
        }

    /** The files come over the window at [at] (pixels of the scene). */
    fun enter(at: Offset) = drag(at) { dropTarget.dragEnter(it) }

    /** They move to [at]. */
    fun moveTo(at: Offset) = drag(at) { dropTarget.dragOver(it) }

    /** They leave the window. */
    fun exit() {
        test.runOnUiThread { dropTarget.dragExit(DropTargetEvent(context)) }
        test.waitForIdle()
    }

    /** They are dropped where they are, at [at]. */
    fun drop(at: Offset) {
        test.runOnUiThread {
            dropAction = mapOperation(source.userAction)
            dropTarget.drop(
                DropTargetDropEvent(context, point(at), source.userAction, source.sourceActions)
            )
        }
        test.waitForIdle()
    }

    private fun drag(at: Offset, send: (DropTargetDragEvent) -> Unit) {
        test.runOnUiThread {
            // AWT answers the action asked, unless the window accepts another one or rejects
            answer = mapOperation(source.userAction)
            send(DropTargetDragEvent(context, point(at), source.userAction, source.sourceActions))
        }
        // The frame after: what the window shows once it knows the files are there
        test.waitForIdle()
    }

    private fun point(at: Offset) = Point(at.x.toInt(), at.y.toInt())

    private companion object {
        val URI_LIST = DataFlavor("text/uri-list;class=java.lang.String")
        val FLAVORS = listOf(DataFlavor.javaFileListFlavor, URI_LIST, DataFlavor.stringFlavor)

        /** The action AWT keeps of several: move, then copy, then link. */
        fun mapOperation(actions: Int): Int =
            listOf(DnDConstants.ACTION_MOVE, DnDConstants.ACTION_COPY, DnDConstants.ACTION_LINK)
                .firstOrNull { actions and it == it } ?: 0
    }
}

/** A screen at the scale 1 (`GraphicsConfiguration` of a component never shown). */
private object UnscaledConfiguration : GraphicsConfiguration() {
    override fun getDevice(): GraphicsDevice = error("No screen in the tests")

    override fun getColorModel(): ColorModel = ColorModel.getRGBdefault()

    override fun getColorModel(transparency: Int): ColorModel = ColorModel.getRGBdefault()

    override fun getDefaultTransform(): AffineTransform = AffineTransform()

    override fun getNormalizingTransform(): AffineTransform = AffineTransform()

    override fun getBounds(): Rectangle = Rectangle(0, 0, WINDOW_WIDTH, WINDOW_HEIGHT)
}
