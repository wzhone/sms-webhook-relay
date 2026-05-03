package one.wzh.smswebhookrelay;

import android.app.AlertDialog;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.SwitchCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;

public class ForwardingConfigAdapter extends RecyclerView.Adapter<ForwardingConfigAdapter.ViewHolder> {
    private final ArrayList<ForwardingConfig> dataSet;
    private final Listener listener;

    public interface Listener {
        void onEdit(ForwardingConfig config);

        void onDataSetChanged();
    }

    public ForwardingConfigAdapter(ArrayList<ForwardingConfig> dataSet, Listener listener) {
        this.dataSet = dataSet;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View row = LayoutInflater.from(parent.getContext()).inflate(R.layout.list_item, parent, false);
        return new ViewHolder(row);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(dataSet.get(position));
    }

    @Override
    public int getItemCount() {
        return dataSet.size();
    }

    public void replaceAll(ArrayList<ForwardingConfig> configs) {
        dataSet.clear();
        dataSet.addAll(configs);
        notifyDataSetChanged();
        listener.onDataSetChanged();
    }

    final class ViewHolder extends RecyclerView.ViewHolder {
        private final TextView sender;
        private final TextView url;
        private final SwitchCompat switchSmsOnOff;
        private final TextView switchSmsLabel;
        private final View editButton;
        private final View deleteButton;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            sender = itemView.findViewById(R.id.text_sender);
            url = itemView.findViewById(R.id.text_url);
            switchSmsOnOff = itemView.findViewById(R.id.switch_sms_on_off);
            switchSmsLabel = itemView.findViewById(R.id.text_sms_on_off);
            editButton = itemView.findViewById(R.id.edit_button);
            deleteButton = itemView.findViewById(R.id.delete_button);
        }

        void bind(ForwardingConfig config) {
            sender.setText(config.getSender());
            url.setText(config.getUrl());

            /*
             * RecyclerView reuses rows. Clear the old listener before changing
             * checked state, otherwise rebinding a recycled row can save a stale
             * value back into SharedPreferences.
             */
            switchSmsOnOff.setOnCheckedChangeListener(null);
            switchSmsOnOff.setChecked(config.getIsSmsEnabled());
            switchSmsLabel.setText(config.getIsSmsEnabled() ? R.string.btn_on : R.string.btn_off);
            switchSmsOnOff.setOnCheckedChangeListener((buttonView, isChecked) -> {
                config.setIsSmsEnabled(isChecked);
                switchSmsLabel.setText(isChecked ? R.string.btn_on : R.string.btn_off);
                config.save();
            });

            editButton.setOnClickListener(view -> listener.onEdit(config));
            deleteButton.setOnClickListener(view -> confirmDelete(config));
        }

        private void confirmDelete(ForwardingConfig config) {
            AlertDialog.Builder builder = new AlertDialog.Builder(itemView.getContext());
            builder.setTitle(R.string.delete_record);
            builder.setMessage(R.string.confirm_delete);

            builder.setPositiveButton(R.string.btn_delete, (dialog, id) -> {
                int position = dataSet.indexOf(config);
                if (position == RecyclerView.NO_POSITION) {
                    return;
                }

                config.remove();
                dataSet.remove(position);
                notifyItemRemoved(position);
                listener.onDataSetChanged();
            });
            builder.setNegativeButton(R.string.btn_cancel, null);
            builder.show();
        }
    }
}
