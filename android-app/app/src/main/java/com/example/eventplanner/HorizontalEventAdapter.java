package com.example.eventplanner;

import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class HorizontalEventAdapter extends RecyclerView.Adapter<HorizontalEventAdapter.EventCardViewHolder> {

    private final List<Event> events = new ArrayList<>();
    private final EventAdapter.EventActions actions;

    public HorizontalEventAdapter(EventAdapter.EventActions actions) {
        this.actions = actions;
    }

    public void setEvents(List<Event> items) {
        events.clear();
        if (items != null) {
            events.addAll(items);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public EventCardViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_event_card, parent, false);
        return new EventCardViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull EventCardViewHolder holder, int position) {
        holder.bind(events.get(position));
    }

    @Override
    public int getItemCount() {
        return events.size();
    }

    class EventCardViewHolder extends RecyclerView.ViewHolder {

        private final TextView title;
        private final TextView subtitle;
        private final TextView description;
        private final ImageButton edit;
        private final ImageButton delete;

        EventCardViewHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.card_title);
            subtitle = itemView.findViewById(R.id.card_subtitle);
            description = itemView.findViewById(R.id.card_description);
            edit = itemView.findViewById(R.id.card_edit);
            delete = itemView.findViewById(R.id.card_delete);
        }

        void bind(Event event) {
            title.setText(event.getTitle());
            subtitle.setText(
                    itemView.getContext().getString(R.string.card_meta, event.getDate(), event.getLocation()));
            description.setText(event.getDescription());
            description.setVisibility(TextUtils.isEmpty(event.getDescription()) ? View.GONE : View.VISIBLE);

            edit.setOnClickListener(v -> actions.onEdit(event));
            delete.setOnClickListener(v -> actions.onDelete(event));
        }
    }
}

