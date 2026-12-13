package com.ks.zipextractor.windows

import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import java.awt.Frame
import java.io.File
import javax.swing.JFileChooser
import javax.swing.SwingUtilities

/**
 * Native Windows COM `IFileOpenDialog` / `IFileSaveDialog` pickers via JNA with Swing `JFileChooser`
 * fallback when COM is unavailable.
 */
internal object FileDialogs {
    fun pickFolder(owner: Frame?, suggestedDir: String?, onPicked: (File?) -> Unit) {
        val hwnd = owner?.let { runCatching { Native.getWindowPointer(it) }.getOrNull() }
        Thread({
            val result = runCatching { showOpenDialog(hwnd, pickFolders = true, allowMultiple = false).firstOrNull() }
            SwingUtilities.invokeLater {
                result.fold(
                    onSuccess = onPicked,
                    onFailure = {
                        System.err.println("KS ZipExtractor: Windows folder picker unavailable ($it)")
                        val chooser = JFileChooser(suggestedDir).apply { fileSelectionMode = JFileChooser.DIRECTORIES_ONLY }
                        val picked = if (chooser.showOpenDialog(owner) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
                        onPicked(picked)
                    },
                )
            }
        }, "win-folder-picker").apply { isDaemon = true }.start()
    }

    fun pickFiles(owner: Frame?, suggestedDir: String?, allowMultiple: Boolean, onPicked: (List<File>) -> Unit) {
        val hwnd = owner?.let { runCatching { Native.getWindowPointer(it) }.getOrNull() }
        Thread({
            val result = runCatching { showOpenDialog(hwnd, pickFolders = false, allowMultiple = allowMultiple) }
            SwingUtilities.invokeLater {
                result.fold(
                    onSuccess = onPicked,
                    onFailure = {
                        System.err.println("KS ZipExtractor: Windows file picker unavailable ($it)")
                        val chooser = JFileChooser(suggestedDir).apply {
                            fileSelectionMode = JFileChooser.FILES_ONLY
                            isMultiSelectionEnabled = allowMultiple
                        }
                        val files = if (chooser.showOpenDialog(owner) == JFileChooser.APPROVE_OPTION) {
                            if (allowMultiple) chooser.selectedFiles.orEmpty().toList() else listOfNotNull(chooser.selectedFile)
                        } else {
                            emptyList()
                        }
                        onPicked(files)
                    },
                )
            }
        }, "win-file-picker").apply { isDaemon = true }.start()
    }

    fun pickSaveFile(owner: Frame?, suggestedPath: String, extension: String, onPicked: (File?) -> Unit) {
        val hwnd = owner?.let { runCatching { Native.getWindowPointer(it) }.getOrNull() }
        Thread({
            val result = runCatching { showSaveDialog(hwnd, suggestedPath, extension) }
            SwingUtilities.invokeLater {
                result.fold(
                    onSuccess = onPicked,
                    onFailure = {
                        System.err.println("KS ZipExtractor: Windows save picker unavailable ($it)")
                        val suggested = File(suggestedPath)
                        val chooser = JFileChooser(suggested.parentFile).apply { selectedFile = suggested }
                        val picked = if (chooser.showSaveDialog(owner) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
                        onPicked(picked)
                    },
                )
            }
        }, "win-save-picker").apply { isDaemon = true }.start()
    }

    private fun showOpenDialog(owner: Pointer?, pickFolders: Boolean, allowMultiple: Boolean): List<File> {
        val ole = NativeLibrary.getInstance("ole32")
        ole.getFunction("CoInitializeEx").invokeInt(arrayOf(Pointer.NULL, COINIT_APARTMENTTHREADED))
        try {
            val dialogRef = PointerByReference()
            check(
                ole.getFunction("CoCreateInstance").invokeInt(
                    arrayOf(guid(CLSID_FILE_OPEN_DIALOG), Pointer.NULL, CLSCTX_INPROC_SERVER, guid(IID_FILE_OPEN_DIALOG), dialogRef),
                ),
            )
            val dialog = dialogRef.value
            try {
                val options = Memory(4)
                check(call(dialog, GET_OPTIONS, options))
                var flags = options.getInt(0) or FOS_FORCEFILESYSTEM
                if (pickFolders) flags = flags or FOS_PICKFOLDERS
                if (allowMultiple) flags = flags or FOS_ALLOWMULTISELECT
                check(call(dialog, SET_OPTIONS, flags))

                val hr = call(dialog, SHOW, owner ?: Pointer.NULL)
                if (hr == ERROR_CANCELLED) return emptyList()
                check(hr)

                if (allowMultiple) {
                    val arrayRef = PointerByReference()
                    check(call(dialog, OPEN_GET_RESULTS, arrayRef))
                    val array = arrayRef.value
                    try {
                        val countRef = IntByReference()
                        check(call(array, ARRAY_GET_COUNT, countRef))
                        val files = mutableListOf<File>()
                        for (i in 0 until countRef.value) {
                            val itemRef = PointerByReference()
                            check(call(array, ARRAY_GET_ITEM_AT, i, itemRef))
                            val item = itemRef.value
                            try {
                                readShellItemPath(ole, item)?.let { files += File(it) }
                            } finally {
                                call(item, RELEASE)
                            }
                        }
                        return files
                    } finally {
                        call(array, RELEASE)
                    }
                } else {
                    val itemRef = PointerByReference()
                    check(call(dialog, GET_RESULT, itemRef))
                    val item = itemRef.value
                    try {
                        return listOfNotNull(readShellItemPath(ole, item)?.let(::File))
                    } finally {
                        call(item, RELEASE)
                    }
                }
            } finally {
                call(dialog, RELEASE)
            }
        } finally {
            ole.getFunction("CoUninitialize").invokeVoid(emptyArray())
        }
    }

    private fun showSaveDialog(owner: Pointer?, suggestedPath: String, extension: String): File? {
        val ole = NativeLibrary.getInstance("ole32")
        ole.getFunction("CoInitializeEx").invokeInt(arrayOf(Pointer.NULL, COINIT_APARTMENTTHREADED))
        try {
            val dialogRef = PointerByReference()
            check(
                ole.getFunction("CoCreateInstance").invokeInt(
                    arrayOf(guid(CLSID_FILE_SAVE_DIALOG), Pointer.NULL, CLSCTX_INPROC_SERVER, guid(IID_FILE_SAVE_DIALOG), dialogRef),
                ),
            )
            val dialog = dialogRef.value
            try {
                val options = Memory(4)
                check(call(dialog, GET_OPTIONS, options))
                check(call(dialog, SET_OPTIONS, options.getInt(0) or FOS_FORCEFILESYSTEM or FOS_OVERWRITEPROMPT))
                val fileName = File(suggestedPath).name
                if (fileName.isNotBlank()) {
                    call(dialog, SET_FILE_NAME, WString(fileName))
                }
                val cleanExt = extension.trimStart('.')
                if (cleanExt.isNotBlank()) {
                    call(dialog, SET_DEFAULT_EXTENSION, WString(cleanExt))
                }
                val hr = call(dialog, SHOW, owner ?: Pointer.NULL)
                if (hr == ERROR_CANCELLED) return null
                check(hr)
                val itemRef = PointerByReference()
                check(call(dialog, GET_RESULT, itemRef))
                val item = itemRef.value
                try {
                    return readShellItemPath(ole, item)?.let(::File)
                } finally {
                    call(item, RELEASE)
                }
            } finally {
                call(dialog, RELEASE)
            }
        } finally {
            ole.getFunction("CoUninitialize").invokeVoid(emptyArray())
        }
    }

    private fun readShellItemPath(ole: NativeLibrary, item: Pointer): String? {
        val pathRef = PointerByReference()
        check(call(item, GET_DISPLAY_NAME, SIGDN_FILESYSPATH, pathRef))
        val path = pathRef.value.getWideString(0)
        ole.getFunction("CoTaskMemFree").invokeVoid(arrayOf(pathRef.value))
        return path
    }

    private fun call(obj: Pointer, slot: Int, vararg args: Any?): Int {
        val fn = Function.getFunction(obj.getPointer(0).getPointer(slot.toLong() * Native.POINTER_SIZE), Function.ALT_CONVENTION)
        return fn.invokeInt(arrayOf(obj, *args))
    }

    private fun check(hr: Int) {
        if (hr < 0) error("HRESULT 0x%08x".format(hr))
    }

    private fun guid(text: String): Memory {
        val clean = text.replace("-", "")
        require(clean.length == 32) { "Invalid GUID: $text" }
        val mem = Memory(16)
        mem.setInt(0, clean.substring(0, 8).toLong(16).toInt())
        mem.setShort(4, clean.substring(8, 12).toInt(16).toShort())
        mem.setShort(6, clean.substring(12, 16).toInt(16).toShort())
        for (i in 0 until 8) {
            mem.setByte(8L + i, clean.substring(16 + i * 2, 18 + i * 2).toInt(16).toByte())
        }
        return mem
    }

    private const val CLSID_FILE_OPEN_DIALOG = "dc1c5a9c-e88a-4dde-a5a1-60f82a20aef7"
    private const val IID_FILE_OPEN_DIALOG = "d57c7288-d4ad-4768-be02-9d969532d960"
    private const val CLSID_FILE_SAVE_DIALOG = "c0b4e2f3-ba21-4773-8dba-335ec946eb8b"
    private const val IID_FILE_SAVE_DIALOG = "84bccd23-5fde-4cdb-aea4-af64b83d78ab"

    private const val RELEASE = 2
    private const val SHOW = 3
    private const val SET_OPTIONS = 9
    private const val GET_OPTIONS = 10
    private const val SET_FILE_NAME = 15
    private const val GET_RESULT = 20
    private const val SET_DEFAULT_EXTENSION = 22
    private const val OPEN_GET_RESULTS = 27
    private const val ARRAY_GET_COUNT = 7
    private const val ARRAY_GET_ITEM_AT = 8
    private const val GET_DISPLAY_NAME = 5

    private const val FOS_OVERWRITEPROMPT = 0x2
    private const val FOS_PICKFOLDERS = 0x20
    private const val FOS_FORCEFILESYSTEM = 0x40
    private const val FOS_ALLOWMULTISELECT = 0x200
    private const val SIGDN_FILESYSPATH = 0x80058000.toInt()
    private const val COINIT_APARTMENTTHREADED = 2
    private const val CLSCTX_INPROC_SERVER = 1
    private const val ERROR_CANCELLED = 0x800704C7.toInt()
}
