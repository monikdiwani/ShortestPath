package com.example.shortestpath;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.ArrayList;

public class inputPage extends AppCompatActivity {

    EditText locationInput;
    Button addStopButton, optimizeRouteButton;
    LinearLayout currentStopsLayout;
    CheckBox checkUseGps;

    ArrayList<String> stops = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_input_page);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
            return insets;
        });

        locationInput = findViewById(R.id.locationInput);
        addStopButton = findViewById(R.id.addStopButton);
        optimizeRouteButton = findViewById(R.id.optimizeRouteButton);
        currentStopsLayout = findViewById(R.id.currentStopsLayout);
        checkUseGps = findViewById(R.id.checkUseGps);

        //➤ Add Stop
        addStopButton.setOnClickListener(v -> {
            String stop = locationInput.getText().toString().trim();

            if(stop.isEmpty()){
                Toast.makeText(this, "Enter a stop", Toast.LENGTH_SHORT).show();
                return;
            }

            stops.add(stop);
            addStopView(stop);
            locationInput.setText("");
        });

        //➤ Optimize & send to RouteOptions
        optimizeRouteButton.setOnClickListener(v -> {

            if(!checkUseGps.isChecked() && stops.size() < 2){
                Toast.makeText(this,"Need Source + Destination OR enable GPS",Toast.LENGTH_SHORT).show();
                return;
            }

            String start = checkUseGps.isChecked() ? "GPS" : stops.get(0);
            String end = stops.get(stops.size()-1);
            String via = getViaStops();

            Intent i = new Intent(inputPage.this, MapActivity.class);
            i.putExtra("startAddress", start);
            i.putExtra("viaAddresses", via);
            i.putExtra("endAddress", end);
            i.putExtra("useGpsStart", checkUseGps.isChecked());
            startActivity(i);
        });

    }


    private void addStopView(String stop){
        // Inflate the stop item layout
        LinearLayout stopItem = (LinearLayout) getLayoutInflater().inflate(R.layout.item_stop, currentStopsLayout, false);

        TextView stopNameText = stopItem.findViewById(R.id.stopName);
        stopNameText.setText(stop);

        ImageView deleteBtn = stopItem.findViewById(R.id.ic_delete);
        deleteBtn.setOnClickListener(v -> {
            currentStopsLayout.removeView(stopItem); // Remove from layout
            stops.remove(stop); // Remove from ArrayList
        });

        currentStopsLayout.addView(stopItem);
    }

    private String getViaStops(){
        if(stops.size() <= 2) return "";
        StringBuilder sb = new StringBuilder();
        for(int i=1;i<stops.size()-1;i++){
            if(sb.length()>0) sb.append(",");
            sb.append(stops.get(i));
        }
        return sb.toString();
    }
}
