package com.base64.tool.ui.batch

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.base64.tool.data.model.BatchResult
import com.base64.tool.databinding.ItemBatchResultBinding

class ResultAdapter : ListAdapter<BatchResult, ResultAdapter.ResultViewHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ResultViewHolder {
        val binding = ItemBatchResultBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ResultViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ResultViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ResultViewHolder(
        private val binding: ItemBatchResultBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: BatchResult) {
            binding.fileName.text = item.fileName
            binding.message.text = item.message
            if (item.success) {
                binding.iconStatus.setImageResource(
                    android.R.drawable.checkbox_on_background
                )
                binding.iconStatus.imageTintList =
                    android.content.res.ColorStateList.valueOf(0xFF1D9E75.toInt())
            } else {
                binding.iconStatus.setImageResource(
                    android.R.drawable.ic_menu_close_clear_cancel
                )
                binding.iconStatus.imageTintList =
                    android.content.res.ColorStateList.valueOf(0xFFE24B4A.toInt())
            }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<BatchResult>() {
            override fun areItemsTheSame(oldItem: BatchResult, newItem: BatchResult): Boolean =
                oldItem.fileName == newItem.fileName

            override fun areContentsTheSame(oldItem: BatchResult, newItem: BatchResult): Boolean =
                oldItem == newItem
        }
    }
}
