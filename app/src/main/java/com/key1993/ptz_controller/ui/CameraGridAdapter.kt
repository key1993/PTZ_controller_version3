package com.key1993.ptz_controller.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.RecyclerView
import com.key1993.ptz_controller.R

class CameraGridAdapter(private val feeds: List<FeedConfig>) :
    RecyclerView.Adapter<CameraGridAdapter.CameraViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CameraViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_camera_feed, parent, false)
        return CameraViewHolder(view)
    }

    override fun onBindViewHolder(holder: CameraViewHolder, position: Int) {
        holder.bind(feeds[position])
    }

    override fun getItemCount(): Int = feeds.size

    class CameraViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val playerView: PlayerView = itemView.findViewById(R.id.playerView)
        private val feedTitle: TextView = itemView.findViewById(R.id.feedTitle)

        fun bind(feed: FeedConfig) {
            feedTitle.text = "Camera ${bindingAdapterPosition + 1}"
            // TODO: Initialize player for this feed
            // This would require implementing video playback for each feed
        }
    }
}
