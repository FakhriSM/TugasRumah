package com.rf.mynotes



import android.Manifest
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
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging

class MainActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private lateinit var adapter: NoteAdapter
    private val notesList = mutableListOf<Note>()

    private lateinit var rvNotes: RecyclerView
    private lateinit var tvEmptyState: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var tvUserEmail: TextView
    private lateinit var btnLogout: ImageButton
    private lateinit var fabAddNote: FloatingActionButton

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
        btnLogout = findViewById(R.id.btnLogout)
        rvNotes = findViewById(R.id.rvNotes)
        tvEmptyState = findViewById(R.id.tvEmptyState)
        progressBar = findViewById(R.id.progressBar)
        fabAddNote = findViewById(R.id.fabAddNote)

        tvUserEmail.text = currentUser.email

        btnLogout.setOnClickListener {
            auth.signOut()
            Toast.makeText(this, "Berhasil Logout", Toast.LENGTH_SHORT).show()
            navigateToLogin()
        }

        setupRecyclerView()
        listenToNotes(currentUser.uid)

        fabAddNote.setOnClickListener {
            showNoteDialog(null)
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
        adapter = NoteAdapter(
            notes = notesList,
            onEditClick = { note -> showNoteDialog(note) },
            onDeleteClick = { note -> confirmDeleteNote(note) }
        )
        rvNotes.layoutManager = LinearLayoutManager(this)
        rvNotes.adapter = adapter
    }

    private fun listenToNotes(userId: String) {
        progressBar.visibility = View.VISIBLE
        db.collection("notes")
            .whereEqualTo("userId", userId)
            .addSnapshotListener { snapshot, error ->
                progressBar.visibility = View.GONE
                if (error != null) {
                    Toast.makeText(this, "Error memuat data: ${error.message}", Toast.LENGTH_SHORT).show()
                    return@addSnapshotListener
                }

                if (snapshot != null) {
                    notesList.clear()
                    for (doc in snapshot.documents) {
                        val note = doc.toObject(Note::class.java)
                        if (note != null) {
                            note.id = doc.id
                            notesList.add(note)
                        }
                    }
                    // Sort descending by timestamp in app logic
                    notesList.sortByDescending { it.timestamp }
                    adapter.updateData(notesList)

                    if (notesList.isEmpty()) {
                        tvEmptyState.visibility = View.VISIBLE
                        rvNotes.visibility = View.GONE
                    } else {
                        tvEmptyState.visibility = View.GONE
                        rvNotes.visibility = View.VISIBLE
                    }
                }
            }
    }

    private fun showNoteDialog(noteToEdit: Note?) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_note, null)
        val tvDialogTitle = dialogView.findViewById<TextView>(R.id.tvDialogTitle)
        val etTitle = dialogView.findViewById<TextInputEditText>(R.id.etTitle)
        val etDescription = dialogView.findViewById<TextInputEditText>(R.id.etDescription)

        val isEditMode = noteToEdit != null
        if (isEditMode) {
            tvDialogTitle.text = "Edit Catatan"
            etTitle.setText(noteToEdit.title)
            etDescription.setText(noteToEdit.description)
        } else {
            tvDialogTitle.text = "Tambah Catatan Baru"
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
                val description = etDescription.text.toString().trim()

                if (title.isEmpty()) {
                    etTitle.error = "Judul tidak boleh kosong"
                    return@setOnClickListener
                }

                val currentUserId = auth.currentUser?.uid ?: return@setOnClickListener

                if (isEditMode && noteToEdit != null) {
                    // Update
                    val updatedData = mapOf(
                        "title" to title,
                        "description" to description,
                        "timestamp" to System.currentTimeMillis()
                    )
                    db.collection("notes").document(noteToEdit.id)
                        .update(updatedData)
                        .addOnSuccessListener {
                            Toast.makeText(this, "Catatan berhasil diperbarui!", Toast.LENGTH_SHORT).show()
                            dialog.dismiss()
                        }
                        .addOnFailureListener { e ->
                            Toast.makeText(this, "Gagal memperbarui: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                } else {
                    // Create
                    val newNote = Note(
                        userId = currentUserId,
                        title = title,
                        description = description,
                        timestamp = System.currentTimeMillis()
                    )
                    db.collection("notes")
                        .add(newNote)
                        .addOnSuccessListener {
                            Toast.makeText(this, "Catatan berhasil ditambahkan!", Toast.LENGTH_SHORT).show()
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

    private fun confirmDeleteNote(note: Note) {
        AlertDialog.Builder(this)
            .setTitle("Hapus Catatan")
            .setMessage("Apakah Anda yakin ingin menghapus catatan '${note.title}'?")
            .setPositiveButton("Hapus") { _, _ ->
                db.collection("notes").document(note.id)
                    .delete()
                    .addOnSuccessListener {
                        Toast.makeText(this, "Catatan dihapus!", Toast.LENGTH_SHORT).show()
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