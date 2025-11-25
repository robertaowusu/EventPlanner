package com.example.eventplanner;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class EventAdapter extends RecyclerView.Adapter<EventAdapter.EventViewHolder> {

    public interface EventActions {
        void onEdit(Event event);
        void onDelete(Event event);
    }

    private final List<Event> events = new ArrayList<>();
    private final EventActions actions;

    public EventAdapter(EventActions actions) {
        this.actions = actions;
    }

    public void replace(List<Event> newEvents) {
        events.clear();
        if (newEvents != null) {
            events.addAll(newEvents);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public EventViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_event, parent, false);
        return new EventViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull EventViewHolder holder, int position) {
        Event event = events.get(position);
        holder.bind(event);
    }

    @Override
    public int getItemCount() {
        return events.size();
    }

    class EventViewHolder extends RecyclerView.ViewHolder {

        private final TextView title;
        private final TextView date;
        private final TextView location;
        private final TextView description;
        private final ImageButton edit;
        private final ImageButton delete;

        EventViewHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.event_title);
            date = itemView.findViewById(R.id.event_date);
            location = itemView.findViewById(R.id.event_location);
            description = itemView.findViewById(R.id.event_description);
            edit = itemView.findViewById(R.id.event_edit);
            delete = itemView.findViewById(R.id.event_delete);
        }

        void bind(Event event) {
            title.setText(event.getTitle());
            date.setText(event.getDate());
            location.setText(event.getLocation());
            description.setText(event.getDescription());

            edit.setOnClickListener(v -> actions.onEdit(event));
            delete.setOnClickListener(v -> actions.onDelete(event));
        }
    }
}

