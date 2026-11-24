package com.example.biensoapp

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.ImageView
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.biensoapp.databinding.ActivityMainBinding
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@SuppressLint("WrongThread")
class MainActivity : AppCompatActivity() {

    private data class Scan(val plate: String, val loai: String, val time: String)

    private lateinit var b: ActivityMainBinding
    private lateinit var db: PlateDb
    private val loaiList = listOf("Xe máy", "Ô tô")

    private var imagePath: String? = null
    private var photoFile: File? = null
    private var scanCount = 0
    private val recent = mutableListOf<Scan>()

    // ---- Launchers ----
    private val takePicture =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
            val f = photoFile
            if (ok && f != null) {
                imagePath = f.absolutePath
                val bm = BitmapFactory.decodeFile(f.absolutePath)
                if (bm != null) showBitmap(rotateByExif(bm, f.absolutePath))
            }
        }

    private val pickImage =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            uri ?: return@registerForActivityResult
            val bm = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            if (bm != null) {
                imagePath = saveBitmap(bm)
                showBitmap(bm)
            }
        }

    private val askCamera =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) launchCamera()
            else Toast.makeText(this, "Cần cấp quyền camera", Toast.LENGTH_SHORT).show()
        }

    // ---- Lifecycle ----
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        db = PlateDb(this)

        val adapter = ArrayAdapter(this, R.layout.spinner_item, loaiList)
        adapter.setDropDownViewResource(R.layout.spinner_dropdown)
        b.spLoai.adapter = adapter

        setStatus("CHƯA NHẬN DẠNG", "#2F5597", "#FFFFFF")
        b.tvResult.text = "Chụp hoặc chọn ảnh biển số để bắt đầu."
        refreshDashboard()

        b.btnCamera.setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED
            ) launchCamera() else askCamera.launch(Manifest.permission.CAMERA)
        }
        b.btnPick.setOnClickListener { pickImage.launch("image/*") }
        b.btnSave.setOnClickListener { saveSample() }
        b.btnCheck.setOnClickListener { checkSample() }
        b.btnList.setOnClickListener { showList() }
    }

    // ---- Giao diện bảng điều khiển ----
    private fun now(): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

    private fun setStatus(text: String, bg: String, fg: String) {
        b.tvStatus.text = text
        b.tvStatus.backgroundTintList = ColorStateList.valueOf(Color.parseColor(bg))
        b.tvStatus.setTextColor(Color.parseColor(fg))
    }

    private fun refreshDashboard() {
        b.tvStatScan.text = scanCount.toString()
        b.tvStatSaved.text = db.all().size.toString()
        b.llRecent.removeAllViews()
        if (recent.isEmpty()) {
            val tv = TextView(this)
            tv.text = "Chưa có lượt nhận dạng nào"
            tv.setTextColor(Color.parseColor("#8FA3C4"))
            tv.textSize = 14f
            b.llRecent.addView(tv)
            return
        }
        for (s in recent) {
            val row = layoutInflater.inflate(R.layout.item_recent, b.llRecent, false)
            row.findViewById<TextView>(R.id.tvRPlate).text = s.plate
            row.findViewById<TextView>(R.id.tvRType).text = s.loai
            row.findViewById<TextView>(R.id.tvRTime).text = s.time
            b.llRecent.addView(row)
        }
    }

    // ---- Chức năng ----
    private fun launchCamera() {
        val f = File(filesDir, "plate_${System.currentTimeMillis()}.jpg")
        photoFile = f
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", f)
        takePicture.launch(uri)
    }

    private fun showBitmap(bm: Bitmap) {
        b.imgPlate.setImageBitmap(bm)
        setStatus("ĐANG NHẬN DẠNG...", "#2F80ED", "#FFFFFF")
        b.tvResult.text = "Đang nhận dạng..."
        PlateRecognizer.recognize(bm) { plate, loai ->
            val t = now()
            scanCount++
            b.tvTime.text = t
            if (plate != null) {
                val type = loai ?: "Xe máy"
                b.edtPlate.setText(plate)
                b.spLoai.setSelection(loaiList.indexOf(type).coerceAtLeast(0))
                recent.add(0, Scan(plate, type, t))
                if (recent.size > 5) recent.removeAt(recent.size - 1)
                checkAndShow(plate, type)
            } else {
                b.edtPlate.setText("")
                setStatus("KHÔNG NHẬN RA", "#EF4444", "#FFFFFF")
                b.tvResult.text = "Không nhận ra biển số, hãy nhập tay hoặc chọn ảnh rõ hơn."
            }
            refreshDashboard()
        }
    }

    private fun norm(s: String) = s.uppercase().filter { it.isLetterOrDigit() }

    /** So biển số với danh sách đã lưu rồi cập nhật nhãn trạng thái. */
    private fun checkAndShow(plate: String, type: String) {
        val key = norm(plate)
        val saved = db.all()
        val exact = saved.firstOrNull { norm(it.bienSo) == key }
        if (exact != null) {
            setStatus("CÓ TRONG DANH SÁCH", "#22E07A", "#0B1426")
            b.tvResult.text = "✔ $plate ($type) đã có trong danh sách đã lưu."
            return
        }
        // OCR có thể đọc sai 1 ký tự: tìm biển gần giống
        val near = saved.firstOrNull { s ->
            val k = norm(s.bienSo)
            k.length == key.length && k.indices.count { k[it] != key[it] } == 1
        }
        if (near != null) {
            setStatus("GẦN GIỐNG MẪU", "#F2B705", "#0B1426")
            b.tvResult.text = "≈ Chưa có $plate, nhưng có biển gần giống: ${near.bienSo}. Hãy kiểm tra lại."
        } else {
            setStatus("CHƯA CÓ", "#EF4444", "#FFFFFF")
            b.tvResult.text = "✘ $plate ($type) chưa có trong danh sách đã lưu."
        }
    }

    /** Mã băm nội dung file ảnh, dùng để nhận ra cùng một ảnh. */
    private fun fileHash(path: String?): String? {
        if (path == null) return null
        return try {
            val f = File(path)
            if (!f.exists()) return null
            val md = java.security.MessageDigest.getInstance("SHA-256")
            f.inputStream().use { ins ->
                val buf = ByteArray(8192)
                while (true) {
                    val n = ins.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            null
        }
    }

    private fun saveSample() {
        val bs = b.edtPlate.text.toString().trim()
        if (bs.isEmpty()) {
            Toast.makeText(this, "Chưa có biển số", Toast.LENGTH_SHORT).show(); return
        }
        val key = norm(bs)
        val saved = db.all()

        // 1. Trùng biển số
        if (saved.any { norm(it.bienSo) == key }) {
            setStatus("ĐÃ CÓ SẴN", "#F2B705", "#0B1426")
            b.tvResult.text = "⚠ Biển $bs đã có trong danh sách, không lưu trùng."
            return
        }

        // 2. Ảnh này đã được lưu làm mẫu (dù biển số đã bị sửa)
        val h = fileHash(imagePath)
        if (h != null) {
            val same = saved.firstOrNull { fileHash(it.imagePath) == h }
            if (same != null) {
                setStatus("ẢNH ĐÃ LƯU", "#EF4444", "#FFFFFF")
                b.tvResult.text =
                    "⛔ Ảnh này đã được lưu làm mẫu cho biển ${same.bienSo}. " +
                            "Không thể lưu lại ảnh này với biển số khác."
                return
            }
        }

        // 3. Biển chỉ khác 1 ký tự so với biển đã lưu (ảnh khác): hỏi lại
        val near = saved.firstOrNull { s ->
            val k = norm(s.bienSo)
            k.length == key.length && k.indices.count { k[it] != key[it] } == 1
        }
        if (near != null) {
            AlertDialog.Builder(this)
                .setTitle("Biển số gần giống mẫu đã lưu")
                .setMessage("Biển $bs chỉ khác 1 ký tự so với ${near.bienSo} đã lưu.\nBạn có chắc đây là xe khác không?")
                .setPositiveButton("Vẫn lưu") { _, _ -> doSave(bs) }
                .setNegativeButton("Hủy", null)
                .show()
        } else {
            doSave(bs)
        }
    }
    private fun doSave(bs: String) {
        val type = b.spLoai.selectedItem.toString()
        db.insert(Plate(bienSo = bs, loaiXe = type, imagePath = imagePath))
        resetForm()
        b.tvResult.text = "✔ Đã lưu mẫu: $bs ($type)"
        refreshDashboard()
    }

    /** Đưa màn hình về trạng thái ban đầu. */
    private fun resetForm() {
        b.imgPlate.setImageDrawable(null)
        b.edtPlate.setText("")
        b.spLoai.setSelection(0)
        b.tvTime.text = "--:--:--"
        imagePath = null
        photoFile = null
        setStatus("CHƯA NHẬN DẠNG", "#2F5597", "#FFFFFF")
    }

    private fun checkSample() {
        val bs = b.edtPlate.text.toString().trim()
        if (bs.isNotEmpty()) {
            b.tvTime.text = now()
            checkAndShow(bs, b.spLoai.selectedItem.toString())
            return
        }
        // Ô biển số trống: mở hộp nhập biển số để đối chiếu
        val input = EditText(this)
        input.hint = "VD: 29A-12345"
        input.inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        input.setPadding(48, 32, 48, 32)
        AlertDialog.Builder(this)
            .setTitle("Nhập biển số cần đối chiếu")
            .setView(input)
            .setPositiveButton("Đối chiếu") { _, _ ->
                val q = input.text.toString().trim()
                if (q.isEmpty()) return@setPositiveButton
                b.tvTime.text = now()
                val found = db.all().firstOrNull { norm(it.bienSo) == norm(q) }
                checkAndShow(q, found?.loaiXe ?: "chưa rõ loại xe")
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun decodeThumb(path: String): Bitmap? {
        val o = BitmapFactory.Options().apply { inSampleSize = 8 }
        return BitmapFactory.decodeFile(path, o)
    }

    private fun showList() {
        var all = db.all()
        if (all.isEmpty()) {
            Toast.makeText(this, "Chưa có mẫu nào", Toast.LENGTH_SHORT).show(); return
        }
        val v = layoutInflater.inflate(R.layout.dialog_list, null)
        val edtSearch = v.findViewById<EditText>(R.id.edtSearch)
        val lv = v.findViewById<ListView>(R.id.lvPlates)
        val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
        var shown: List<Plate> = all

        val adapter = object : BaseAdapter() {
            override fun getCount() = shown.size
            override fun getItem(position: Int) = shown[position]
            override fun getItemId(position: Int) = shown[position].id
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val row = convertView
                    ?: layoutInflater.inflate(R.layout.item_plate, parent, false)
                val plate = shown[position]
                row.findViewById<TextView>(R.id.tvPlate).text = plate.bienSo
                row.findViewById<TextView>(R.id.tvInfo).text =
                    "${plate.loaiXe} · ${fmt.format(Date(plate.time))}"
                val img = row.findViewById<ImageView>(R.id.imgThumb)
                val bm = plate.imagePath?.let { decodeThumb(it) }
                if (bm != null) img.setImageBitmap(bm)
                else img.setImageResource(android.R.drawable.ic_menu_gallery)
                return row
            }
        }

        fun refresh() {
            val key = norm(edtSearch.text.toString())
            shown = when {
                key.isEmpty() -> all
                key.length < 3 -> all.filter { norm(it.bienSo).startsWith(key) }
                else -> all.filter { norm(it.bienSo).contains(key) }
            }
            adapter.notifyDataSetChanged()
        }

        lv.adapter = adapter
        edtSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, bf: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { refresh() }
        })

        lv.setOnItemClickListener { _, _, pos, _ ->
            val p = shown[pos]
            AlertDialog.Builder(this)
                .setMessage("Xóa ${p.bienSo}?")
                .setPositiveButton("Xóa") { _, _ ->
                    db.delete(p.id)
                    all = db.all()
                    refresh()
                    b.tvResult.text = "Đã xóa ${p.bienSo}"
                    refreshDashboard()
                }
                .setNegativeButton("Hủy", null)
                .show()
        }

        AlertDialog.Builder(this)
            .setTitle("Mẫu đã lưu · nhấn vào mẫu để xóa")
            .setView(v)
            .setNegativeButton("Đóng", null)
            .show()
    }

    // ---- Tiện ích ----
    private fun saveBitmap(bm: Bitmap): String {
        val f = File(filesDir, "plate_${System.currentTimeMillis()}.jpg")
        FileOutputStream(f).use { bm.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return f.absolutePath
    }

    private fun rotateByExif(bm: Bitmap, path: String): Bitmap {
        val degrees = when (ExifInterface(path)
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bm
        val m = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bm, 0, 0, bm.width, bm.height, m, true)
    }
}