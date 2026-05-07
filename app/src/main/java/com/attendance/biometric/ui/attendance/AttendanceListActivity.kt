package com.attendance.biometric.ui.attendance

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.attendance.biometric.R
import com.attendance.biometric.data.db.AppDatabase
import com.attendance.biometric.data.model.AttendanceRecord
import com.attendance.biometric.data.model.AttendanceType
import com.attendance.biometric.data.repository.AttendanceRepository
import com.attendance.biometric.databinding.ActivityAttendanceListBinding
import com.attendance.biometric.utils.SessionManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AttendanceListActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAttendanceListBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAttendanceListBinding.inflate(layoutInflater)
        setContentView(binding.root)
        supportActionBar?.apply { title = "Attendance History"; setDisplayHomeAsUpEnabled(true) }

        val adapter = AttendanceAdapter()
        binding.recyclerView.layoutManager = LinearLayoutManager(this)
        binding.recyclerView.adapter = adapter

        val userId = SessionManager.getInstance(this).getUserId()
        AttendanceRepository(AppDatabase.getInstance(this).attendanceDao())
            .getAllAttendance(userId)
            .observe(this) { list ->
                if (list.isEmpty()) {
                    binding.tvEmpty.visibility      = View.VISIBLE
                    binding.recyclerView.visibility = View.GONE
                } else {
                    binding.tvEmpty.visibility      = View.GONE
                    binding.recyclerView.visibility = View.VISIBLE
                    adapter.submitList(list)
                }
            }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed(); return true
    }
}

class AttendanceAdapter : RecyclerView.Adapter<AttendanceAdapter.VH>() {

    private var items = listOf<AttendanceRecord>()
    private val fmt   = SimpleDateFormat("dd MMM yyyy  •  hh:mm a", Locale.getDefault())

    fun submitList(list: List<AttendanceRecord>) { items = list; notifyDataSetChanged() }

    override fun getItemCount() = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_attendance, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(items[position])

    inner class VH(v: View) : RecyclerView.ViewHolder(v) {
        private val tvType:     TextView = v.findViewById(R.id.tvType)
        private val tvDateTime: TextView = v.findViewById(R.id.tvDateTime)
        private val tvLocation: TextView = v.findViewById(R.id.tvLocation)

        fun bind(r: AttendanceRecord) {
            val isIn = r.type == AttendanceType.CHECK_IN
            tvType.text      = if (isIn) "✅  Check-In" else "🔴  Check-Out"
            tvType.setTextColor(itemView.context.getColor(
                if (isIn) R.color.check_in_color else R.color.check_out_color
            ))
            tvDateTime.text  = fmt.format(Date(r.timestamp))
            tvLocation.text  = "📍 ${"%.4f".format(r.latitude)}, ${"%.4f".format(r.longitude)}"
        }
    }
}
