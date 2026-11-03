package com.klaver.notes.presentation.view.misc.tristatecheckbox

import android.content.Context
import android.view.LayoutInflater
import android.view.View.OnClickListener
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.checkbox.MaterialCheckBox
import com.klaver.notes.databinding.ChoiceItemTriStateBinding
import com.klaver.notes.presentation.dp

/**
 * Liste à cases à trois états ([MaterialCheckBox.STATE_UNCHECKED],
 * [MaterialCheckBox.STATE_CHECKED], [MaterialCheckBox.STATE_INDETERMINATE]), habillées par le thème
 * de Commons.
 */
fun AlertDialog.Builder.setMultiChoiceTriStateItems(
    context: Context,
    items: Array<String>,
    checkedStates: IntArray,
    onMultiChoiceClickListener: (index: Int, state: Int) -> Unit,
): AlertDialog.Builder {

    val adapter = TriStateListAdapter(context, items, checkedStates, onMultiChoiceClickListener)
    val recyclerView =
        RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context)
            setPadding(0, 8.dp, 0, 0)
            this.adapter = adapter
        }
    setView(recyclerView)
    return this
}

private class TriStateListAdapter(
    private val context: Context,
    private val items: Array<String>,
    private val checkedStates: IntArray,
    private val onItemClick: (index: Int, state: Int) -> Unit,
) : RecyclerView.Adapter<TriStateListAdapter.ViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return ViewHolder(ChoiceItemTriStateBinding.inflate(LayoutInflater.from(context)))
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.bind(item, checkedStates[position])
        val onClickListener = OnClickListener {
            val position = holder.bindingAdapterPosition
            // Partiellement cochée -> décochée, comme une case cochée
            val newState =
                if (checkedStates[position] == MaterialCheckBox.STATE_UNCHECKED) {
                    MaterialCheckBox.STATE_CHECKED
                } else MaterialCheckBox.STATE_UNCHECKED
            checkedStates[position] = newState
            onItemClick(position, newState)
            notifyItemChanged(position)
        }
        holder.binding.Layout.setOnClickListener(onClickListener)
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(val binding: ChoiceItemTriStateBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: String, state: Int) {
            binding.CheckBox.checkedState = state
            binding.Text.text = item
        }
    }
}
