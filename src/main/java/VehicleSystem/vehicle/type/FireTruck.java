package VehicleSystem.vehicle.type;

import VehicleSystem.vehicle.Vehicle;
import VehicleSystem.behavior.EmergencyDriver;

public class FireTruck extends Vehicle {
    public FireTruck(double startX, double startY, int i, int i1, double v, EmergencyDriver emergencyBehavior) {
        // Xe cứu hỏa bự nhất: rộng 32 (gần choán hết làn), dài 85, não ưu tiên khẩn cấp
        super(startX, startY, 18.0, 40.0, 1.0, new EmergencyDriver());
    }
}