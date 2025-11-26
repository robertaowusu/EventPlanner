package com.example.eventplanner;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class DashboardAdapter extends RecyclerView.Adapter<DashboardAdapter.SectionViewHolder> {

    private final List<DashboardSection> sections = new ArrayList<>();
    private final EventAdapter.EventActions actions;

    public DashboardAdapter(EventAdapter.EventActions actions) {
        this.actions = actions;
    }

    public void setSections(List<DashboardSection> newSections) {
        sections.clear();
        if (newSections != null) {
            sections.addAll(newSections);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public SectionViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_dashboard_section, parent, false);
        return new SectionViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull SectionViewHolder holder, int position) {
        holder.bind(sections.get(position));
    }

    @Override
    public int getItemCount() {
        return sections.size();
    }

    class SectionViewHolder extends RecyclerView.ViewHolder {
        private final TextView title;
        private final RecyclerView list;

        SectionViewHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.section_title);
            list = itemView.findViewById(R.id.section_list);
            list.setLayoutManager(
                    new LinearLayoutManager(itemView.getContext(), RecyclerView.HORIZONTAL, false));
        }

        void bind(DashboardSection section) {
            title.setText(section.getTitle());
            HorizontalEventAdapter adapter = new HorizontalEventAdapter(actions);
            list.setAdapter(adapter);
            adapter.setEvents(section.getEvents());
        }
    }
}

