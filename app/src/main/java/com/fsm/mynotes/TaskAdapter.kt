package com.fsm.mynotes

import android.graphics.Color
import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class TaskAdapter(
    private var tasks: List<Task>,
    private val onToggleDone: (Task, Boolean) -> Unit,
    private val onEditClick: (Task) -> Unit,
    private val onDeleteClick: (Task) -> Unit
) : RecyclerView.Adapter<TaskAdapter.TaskViewHolder>() {

    class TaskViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val cbIsDone: CheckBox = itemView.findViewById(R.id.cbIsDone)
        val tvTitle: TextView = itemView.findViewById(R.id.tvTitle)
        val tvCourse: TextView = itemView.findViewById(R.id.tvCourse)
        val tvDeadline: TextView = itemView.findViewById(R.id.tvDeadline)
        val tvStatus: TextView = itemView.findViewById(R.id.tvStatus)
        val btnEdit: ImageButton = itemView.findViewById(R.id.btnEdit)
        val btnDelete: ImageButton = itemView.findViewById(R.id.btnDelete)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TaskViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_task, parent, false)
        return TaskViewHolder(view)
    }

    override fun onBindViewHolder(holder: TaskViewHolder, position: Int) {
        val task = tasks[position]

        holder.tvTitle.text = task.title
        holder.tvCourse.text = if (task.course.isNotEmpty()) "Mata Kuliah: ${task.course}" else ""
        holder.tvDeadline.text = if (task.deadline.isNotEmpty()) "Deadline: ${task.deadline}" else ""

        // Reset listener to avoid unwanted callbacks during view reuse
        holder.cbIsDone.setOnCheckedChangeListener(null)
        holder.cbIsDone.isChecked = task.isDone

        if (task.isDone) {
            holder.tvTitle.paintFlags = holder.tvTitle.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            holder.tvTitle.setTextColor(Color.GRAY)
            holder.tvStatus.text = "✓ Selesai"
            holder.tvStatus.setBackgroundResource(R.drawable.bg_status_completed)
            holder.tvStatus.setTextColor(Color.parseColor("#2E7D32"))
        } else {
            holder.tvTitle.paintFlags = holder.tvTitle.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
            holder.tvTitle.setTextColor(Color.BLACK)
            holder.tvStatus.text = "⏳ Belum Selesai"
            holder.tvStatus.setBackgroundResource(R.drawable.bg_status_pending)
            holder.tvStatus.setTextColor(Color.parseColor("#E65100"))
        }

        // CheckBox click
        holder.cbIsDone.setOnCheckedChangeListener { _, isChecked ->
            onToggleDone(task, isChecked)
        }

        // Tapping card toggles status
        holder.itemView.setOnClickListener {
            onToggleDone(task, !task.isDone)
        }

        holder.btnEdit.setOnClickListener { onEditClick(task) }
        holder.btnDelete.setOnClickListener { onDeleteClick(task) }
    }

    override fun getItemCount(): Int = tasks.size

    fun updateData(newTasks: List<Task>) {
        tasks = newTasks
        notifyDataSetChanged()
    }
}
