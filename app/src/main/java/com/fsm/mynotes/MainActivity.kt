package com.fsm.mynotes

import android.Manifest
import android.app.DatePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.ChipGroup
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import java.util.Calendar
import java.util.Locale

class MainActivity : AppCompatActivity() {

    enum class FilterType {
        ALL, PENDING, COMPLETED
    }

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private lateinit var adapter: TaskAdapter
    private val masterTasksList = mutableListOf<Task>()
    private var currentFilter = FilterType.ALL

    private lateinit var rvTasks: RecyclerView
    private lateinit var tvEmptyState: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var tvUserEmail: TextView
    private lateinit var tvTaskStats: TextView
    private lateinit var btnLogout: ImageButton
    private lateinit var fabAddTask: FloatingActionButton
    private lateinit var chipGroupFilter: ChipGroup

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        auth = FirebaseAuth.getInstance()
        val currentUser = auth.currentUser
        if (currentUser == null) {
            navigateToLogin()
            return
        }

        setContentView(R.layout.activity_main)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        db = FirebaseFirestore.getInstance()

        tvUserEmail = findViewById(R.id.tvUserEmail)
        tvTaskStats = findViewById(R.id.tvTaskStats)
        btnLogout = findViewById(R.id.btnLogout)
        rvTasks = findViewById(R.id.rvTasks)
        tvEmptyState = findViewById(R.id.tvEmptyState)
        progressBar = findViewById(R.id.progressBar)
        fabAddTask = findViewById(R.id.fabAddTask)
        chipGroupFilter = findViewById(R.id.chipGroupFilter)

        tvUserEmail.text = currentUser.email

        btnLogout.setOnClickListener {
            auth.signOut()
            Toast.makeText(this, "Berhasil Logout", Toast.LENGTH_SHORT).show()
            navigateToLogin()
        }

        setupRecyclerView()
        setupFilterChips()
        listenToTasks(currentUser.uid)

        fabAddTask.setOnClickListener {
            showTaskDialog(null)
        }

        requestNotificationPermission()
        fetchFCMToken()
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    101
                )
            }
        }
    }

    private fun fetchFCMToken() {
        Log.i("FCMToken", "Mulai mengambil token FCM...")
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (task.isSuccessful) {
                val token = task.result
                Log.i("FCMToken", "=== FCM TOKEN SUCCESS ===")
                Log.i("FCMToken", token ?: "Token null")
                Log.i("FCMToken", "=========================")
            } else {
                Log.e("FCMToken", "=== FCM TOKEN FAILED ===", task.exception)
            }
        }
    }

    private fun setupRecyclerView() {
        adapter = TaskAdapter(
            tasks = emptyList(),
            onToggleDone = { task, isChecked -> toggleTaskDone(task, isChecked) },
            onEditClick = { task -> showTaskDialog(task) },
            onDeleteClick = { task -> confirmDeleteTask(task) }
        )
        rvTasks.layoutManager = LinearLayoutManager(this)
        rvTasks.adapter = adapter
    }

    private fun setupFilterChips() {
        chipGroupFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull() ?: R.id.chipFilterAll
            currentFilter = when (checkedId) {
                R.id.chipFilterPending -> FilterType.PENDING
                R.id.chipFilterCompleted -> FilterType.COMPLETED
                else -> FilterType.ALL
            }
            applyFilter()
        }
    }

    private fun applyFilter() {
        val totalCount = masterTasksList.size
        val completedCount = masterTasksList.count { it.isDone }
        val pendingCount = totalCount - completedCount
        tvTaskStats.text = "Total: $totalCount Tugas • ⏳ $pendingCount Belum Selesai • ✓ $completedCount Selesai"

        val filteredTasks = when (currentFilter) {
            FilterType.ALL -> masterTasksList
            FilterType.PENDING -> masterTasksList.filter { !it.isDone }
            FilterType.COMPLETED -> masterTasksList.filter { it.isDone }
        }

        adapter.updateData(filteredTasks)

        if (filteredTasks.isEmpty()) {
            tvEmptyState.text = when (currentFilter) {
                FilterType.ALL -> "Belum ada tugas.\nKlik tombol (+) di bawah untuk membuat tugas baru."
                FilterType.PENDING -> "Tidak ada tugas yang belum selesai."
                FilterType.COMPLETED -> "Belum ada tugas yang selesai."
            }
            tvEmptyState.visibility = View.VISIBLE
            rvTasks.visibility = View.GONE
        } else {
            tvEmptyState.visibility = View.GONE
            rvTasks.visibility = View.VISIBLE
        }
    }

    private fun listenToTasks(userId: String) {
        progressBar.visibility = View.VISIBLE
        db.collection("tasks")
            .whereEqualTo("userId", userId)
            .addSnapshotListener { snapshot, error ->
                progressBar.visibility = View.GONE
                if (error != null) {
                    Toast.makeText(this, "Error memuat data: ${error.message}", Toast.LENGTH_SHORT).show()
                    return@addSnapshotListener
                }

                if (snapshot != null) {
                    masterTasksList.clear()
                    for (doc in snapshot.documents) {
                        val task = doc.toObject(Task::class.java)
                        if (task != null) {
                            task.id = doc.id
                            masterTasksList.add(task)
                        }
                    }
                    // Sort descending by createdAt
                    masterTasksList.sortByDescending { it.createdAt }
                    applyFilter()
                }
            }
    }

    private fun toggleTaskDone(task: Task, isDone: Boolean) {
        db.collection("tasks").document(task.id)
            .update("isDone", isDone)
            .addOnFailureListener { e ->
                Toast.makeText(this, "Gagal mengubah status: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun showTaskDialog(taskToEdit: Task?) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_task, null)
        val tvDialogTitle = dialogView.findViewById<TextView>(R.id.tvDialogTitle)
        val etTitle = dialogView.findViewById<TextInputEditText>(R.id.etTitle)
        val etCourse = dialogView.findViewById<TextInputEditText>(R.id.etCourse)
        val etDeadline = dialogView.findViewById<TextInputEditText>(R.id.etDeadline)

        val isEditMode = taskToEdit != null
        if (isEditMode) {
            tvDialogTitle.text = "Edit Tugas"
            etTitle.setText(taskToEdit.title)
            etCourse.setText(taskToEdit.course)
            etDeadline.setText(taskToEdit.deadline)
        } else {
            tvDialogTitle.text = "Tambah Tugas Baru"
        }

        // Date Picker setup for etDeadline
        etDeadline.setOnClickListener {
            val calendar = Calendar.getInstance()
            val year = calendar.get(Calendar.YEAR)
            val month = calendar.get(Calendar.MONTH)
            val day = calendar.get(Calendar.DAY_OF_MONTH)

            val datePickerDialog = DatePickerDialog(
                this,
                { _, selectedYear, selectedMonth, selectedDay ->
                    val selectedDate = String.format(
                        Locale.getDefault(),
                        "%02d/%02d/%d",
                        selectedDay,
                        selectedMonth + 1,
                        selectedYear
                    )
                    etDeadline.setText(selectedDate)
                },
                year,
                month,
                day
            )
            datePickerDialog.show()
        }

        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .setPositiveButton(if (isEditMode) "Simpan" else "Tambah", null)
            .setNegativeButton("Batal", null)
            .create()

        dialog.setOnShowListener {
            val positiveBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            positiveBtn.setOnClickListener {
                val title = etTitle.text.toString().trim()
                val course = etCourse.text.toString().trim()
                val deadline = etDeadline.text.toString().trim()

                if (title.isEmpty()) {
                    etTitle.error = "Judul tugas tidak boleh kosong"
                    return@setOnClickListener
                }

                val currentUserId = auth.currentUser?.uid ?: return@setOnClickListener

                if (isEditMode && taskToEdit != null) {
                    val updatedData = mapOf(
                        "title" to title,
                        "course" to course,
                        "deadline" to deadline
                    )
                    db.collection("tasks").document(taskToEdit.id)
                        .update(updatedData)
                        .addOnSuccessListener {
                            Toast.makeText(this, "Tugas berhasil diperbarui!", Toast.LENGTH_SHORT).show()
                            dialog.dismiss()
                        }
                        .addOnFailureListener { e ->
                            Toast.makeText(this, "Gagal memperbarui: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                } else {
                    val newTask = Task(
                        userId = currentUserId,
                        title = title,
                        course = course,
                        deadline = deadline,
                        isDone = false,
                        createdAt = System.currentTimeMillis()
                    )
                    db.collection("tasks")
                        .add(newTask)
                        .addOnSuccessListener {
                            Toast.makeText(this, "Tugas berhasil ditambahkan!", Toast.LENGTH_SHORT).show()
                            dialog.dismiss()
                        }
                        .addOnFailureListener { e ->
                            Toast.makeText(this, "Gagal menambahkan: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                }
            }
        }

        dialog.show()
    }

    private fun confirmDeleteTask(task: Task) {
        AlertDialog.Builder(this)
            .setTitle("Hapus Tugas")
            .setMessage("Apakah Anda yakin ingin menghapus tugas '${task.title}'?")
            .setPositiveButton("Hapus") { _, _ ->
                db.collection("tasks").document(task.id)
                    .delete()
                    .addOnSuccessListener {
                        Toast.makeText(this, "Tugas dihapus!", Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(this, "Gagal menghapus: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun navigateToLogin() {
        val intent = Intent(this, LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }
}
