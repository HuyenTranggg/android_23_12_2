package com.example.filemanagement

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.ContextMenu
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ListView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var listView: ListView
    private var currentPath: File = Environment.getExternalStorageDirectory()
    private var fileList: Array<File> = arrayOf()
    private var clipboardFile: File? = null

    companion object {
        private const val PERMISSION_REQUEST_CODE = 100
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)

        listView = findViewById(R.id.listView)
        registerForContextMenu(listView)

        if (checkPermission()) {
            loadFiles()
        } else {
            requestPermission()
        }

        listView.setOnItemClickListener { _, _, position, _ ->
            val selectedFile = fileList[position]
            if (selectedFile.isDirectory) {
                currentPath = selectedFile
                loadFiles()
            } else {
                openFile(selectedFile)
            }
        }
    }

    private fun loadFiles() {
        supportActionBar?.title = currentPath.absolutePath
        val files = currentPath.listFiles()
        if (files != null) {
            fileList = files
            val fileNames = files.map { if (it.isDirectory) "[DIR] ${it.name}" else it.name }
            listView.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, fileNames)
        }
    }

    private fun checkPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            val read = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE)
            val write = ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            read == PackageManager.PERMISSION_GRANTED && write == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
            intent.data = Uri.parse("package:${packageName}")
            startActivity(intent)
        } else {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE),
                PERMISSION_REQUEST_CODE
            )
        }
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menu?.add(0, 1, 0, "Tạo thư mục")
        menu?.add(0, 2, 0, "Tạo file văn bản")
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            1 -> showInputDialog("Tạo thư mục") { name -> createDirectory(name) }
            2 -> showInputDialog("Tạo file (.txt)") { name -> createTextFile(name) }
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onCreateContextMenu(menu: ContextMenu?, v: View?, menuInfo: ContextMenu.ContextMenuInfo?) {
        super.onCreateContextMenu(menu, v, menuInfo)
        val info = menuInfo as AdapterView.AdapterContextMenuInfo
        val selectedFile = fileList[info.position]

        menu?.setHeaderTitle(selectedFile.name)
        menu?.add(0, 1, 0, "Đổi tên")
        menu?.add(0, 2, 0, "Xóa")
        if (!selectedFile.isDirectory) {
            menu?.add(0, 3, 0, "Sao chép")
        }
    }

    override fun onContextItemSelected(item: MenuItem): Boolean {
        val info = item.menuInfo as AdapterView.AdapterContextMenuInfo
        val selectedFile = fileList[info.position]

        when (item.itemId) {
            1 -> showInputDialog("Đổi tên", selectedFile.name) { newName -> renameFile(selectedFile, newName) }
            2 -> showConfirmDialog("Xóa", "Bạn có chắc muốn xóa không?") { deleteFile(selectedFile) }
            3 -> {
                clipboardFile = selectedFile
                Toast.makeText(this, "Đã sao chép", Toast.LENGTH_SHORT).show()
                showConfirmDialog("Dán", "Bạn có muốn dán vào đây không?") { pasteFile() }
            }
        }
        return super.onContextItemSelected(item)
    }

    private fun openFile(file: File) {
        val uri = FileProvider.getUriForFile(this, "${packageName}.provider", file)
        val intent = Intent(Intent.ACTION_VIEW)
        val extension = file.extension.lowercase()

        when (extension) {
            "txt" -> intent.setDataAndType(uri, "text/plain")
            "jpg", "jpeg", "png", "bmp" -> intent.setDataAndType(uri, "image/*")
            else -> {
                Toast.makeText(this, "Không hỗ trợ loại file này", Toast.LENGTH_SHORT).show()
                return
            }
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(intent)
    }

    private fun createDirectory(name: String) {
        val newDir = File(currentPath, name)
        if (newDir.mkdir()) loadFiles() else Toast.makeText(this, "Lỗi tạo thư mục", Toast.LENGTH_SHORT).show()
    }

    private fun createTextFile(name: String) {
        val fileName = if (name.endsWith(".txt")) name else "$name.txt"
        val newFile = File(currentPath, fileName)
        try {
            newFile.createNewFile()
            loadFiles()
        } catch (e: Exception) {
            Toast.makeText(this, "Lỗi tạo file", Toast.LENGTH_SHORT).show()
        }
    }

    private fun renameFile(file: File, newName: String) {
        val dest = File(file.parent, newName)
        if (file.renameTo(dest)) loadFiles() else Toast.makeText(this, "Lỗi đổi tên", Toast.LENGTH_SHORT).show()
    }

    private fun deleteFile(file: File) {
        if (file.isDirectory) file.deleteRecursively() else file.delete()
        loadFiles()
    }

    private fun pasteFile() {
        clipboardFile?.let {
            val dest = File(currentPath, it.name)
            it.copyTo(dest, true)
            loadFiles()
        }
    }

    private fun showInputDialog(title: String, initialValue: String = "", onResult: (String) -> Unit) {
        val input = EditText(this)
        input.setText(initialValue)
        AlertDialog.Builder(this).setTitle(title).setView(input)
            .setPositiveButton("OK") { _, _ -> onResult(input.text.toString()) }
            .setNegativeButton("Hủy", null).show()
    }

    private fun showConfirmDialog(title: String, message: String, onConfirm: () -> Unit) {
        AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setPositiveButton("Đồng ý") { _, _ -> onConfirm() }
            .setNegativeButton("Hủy", null).show()
    }

    override fun onBackPressed() {
        if (currentPath != Environment.getExternalStorageDirectory()) {
            currentPath = currentPath.parentFile ?: Environment.getExternalStorageDirectory()
            loadFiles()
        } else {
            super.onBackPressed()
        }
    }
}
