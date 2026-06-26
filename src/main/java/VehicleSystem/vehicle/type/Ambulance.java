package VehicleSystem.vehicle.type;

import VehicleSystem.vehicle.Vehicle;
import VehicleSystem.behavior.EmergencyDriver;

public class Ambulance extends Vehicle {
    public Ambulance(double startX, double startY, int i, int i1, double v, EmergencyDriver emergencyBehavior) {
        // Rộng 25, Dài 60
        super(startX, startY, 16.0, 38.0, 1.0, new EmergencyDriver());
    }
}
