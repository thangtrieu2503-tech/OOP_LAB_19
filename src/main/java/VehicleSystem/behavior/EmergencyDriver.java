package VehicleSystem.behavior;

import VehicleSystem.vehicle.Vehicle;
import MapSystem.light.LightState;
import MapSystem.light.TrafficController;

import java.util.List;

public class EmergencyDriver implements DrivingStrategy {

    @Override
    public void drive(Vehicle me, List<Vehicle> allVehicles) {
        double targetMaxSpeed = me.getBaseMaxSpeed() * 1.3;
        double targetAcceleration = 0.08;
        double carDirX = Math.cos(Math.toRadians(me.getAngle()));
        double carDirY = Math.sin(Math.toRadians(me.getAngle()));

        boolean isInsideIntersection = false;
        double distToNode = Double.MAX_VALUE;
        double boxSize = 25.0;

        if (me.getTargetNode() != null) {
            distToNode = me.getPosition().distanceTo(me.getTargetNode().getPosition());
            double carX = me.getX();
            double carY = me.getY();
            double targetX = me.getTargetNode().getPosition().getX();
            double targetY = me.getTargetNode().getPosition().getY();
            isInsideIntersection = Math.abs(carX - targetX) < boxSize && Math.abs(carY - targetY) < boxSize;
        }

        // =========================================================================
        // 🚀 PHẦN 1: EMERGENCY - VƯỢT ĐÈN NHƯNG ĐI CHẬM TẠI NGÃ TƯ
        // =========================================================================
        if (me.getTargetNode() != null && me.getTargetNode().getTrafficController() != null) {
            TrafficController controller = me.getTargetNode().getTrafficController();
            if (!controller.getLights().isEmpty()) {
                int lightIndex = (Math.abs(me.getY() - me.getTargetNode().getPosition().getY()) >
                        Math.abs(me.getX() - me.getTargetNode().getPosition().getX())) ? 1 : 0;
                if (lightIndex >= controller.getLights().size()) lightIndex = 0;

                LightState currentState = controller.getLights().get(lightIndex).getCurrentState();
                double dxToTarget = me.getTargetNode().getPosition().getX() - me.getX();
                double dyToTarget = me.getTargetNode().getPosition().getY() - me.getY();
                boolean isTargetInFront = (dxToTarget * carDirX + dyToTarget * carDirY) > 0;

                if (!isInsideIntersection && isTargetInFront &&
                        (currentState == LightState.RED || currentState == LightState.YELLOW)) {
                    double stopLine = boxSize + (me.getLength() / 2.0);
                    if (distToNode <= stopLine + 60.0) {
                        targetMaxSpeed = me.getBaseMaxSpeed() * 0.6;
                    }
                }
            }
        }

        // =========================================================================
        // 🚀 PHẦN 2: RADAR RẼ LÀN, HÚ CÒI & TÌM CHỖ TRỐNG
        // =========================================================================
        boolean obstacleAhead = false;
        boolean mustYieldAtIntersection = false;
        double minDistance = Double.MAX_VALUE;
        Vehicle vehicleAhead = null;
        int myLane = me.getCurrentLane();

        boolean[] laneBlocked = {false, false, false};

        for (Vehicle other : allVehicles) {
            if (other == me) continue;

            double dx = other.getX() - me.getX();
            double dy = other.getY() - me.getY();
            double dist = Math.sqrt(dx * dx + dy * dy);
            if (dist > 180.0) continue;

            double otherDirX = Math.cos(Math.toRadians(other.getAngle()));
            double otherDirY = Math.sin(Math.toRadians(other.getAngle()));
            double directionDotProduct = (carDirX * otherDirX) + (carDirY * otherDirY);
            if (directionDotProduct < -0.5) continue;

            double forwardDist = dx * carDirX + dy * carDirY;
            double sideDist = dx * (-carDirY) + dy * carDirX;
            double angleDiff = Math.abs(me.getAngle() - other.getAngle());
            boolean isSameDirection = (angleDiff < 45 || angleDiff > 315);

            // Ép xe khác nhường đường
            if (isSameDirection && forwardDist > 0 && forwardDist < 150.0) {
                if (Math.abs(sideDist) < 25.0) {
                    other.setRequestedToYield(true);
                }
            }

            // Quét các làn đang bị chặn
            if (isSameDirection && forwardDist > -20.0 && forwardDist < 120.0) {
                int otherLane = other.getCurrentLane();
                if (otherLane >= 0 && otherLane < 3) {
                    laneBlocked[otherLane] = true;
                }
            }

            // Bắt vật cản ngay trước mặt
            if (isSameDirection && forwardDist > 0 && forwardDist < 120.0) {
                double lateralSafe = (me.getWidth() / 2.0) + (other.getWidth() / 2.0) + 4.0;
                if (Math.abs(sideDist) < lateralSafe) {
                    if (forwardDist < minDistance) {
                        minDistance = forwardDist;
                        obstacleAhead = true;
                        vehicleAhead = other;
                    }
                }
            }

            // Ngã tư: Nếu đụng xe ưu tiên khác hoặc xe kẹt cứng
            if (me.getTargetNode() != null && me.getTargetNode() == other.getTargetNode()) {
                if (distToNode < 90.0 && dist < 80.0) {
                    if (other.getSpeed() > 0.5) {
                        boolean isOtherEmergency = other.getType().equals("AMBULANCE") || other.getType().equals("FIRE_TRUCK");
                        if (isOtherEmergency) {
                            if (System.identityHashCode(me) < System.identityHashCode(other)) {
                                mustYieldAtIntersection = true;
                                minDistance = Math.min(minDistance, dist);
                            }
                        } else {
                            if (dist < 40.0) mustYieldAtIntersection = true;
                        }
                    }
                }
            }
        }

        // =========================================================================
        // 🚀 PHẦN 3: ƯU TIÊN HÚ CÒI ĐUỔI XE KHÁC, CHỈ LÁCH KHI SÁT ĐÍT
        // =========================================================================
        if (mustYieldAtIntersection) {
            targetAcceleration = -4.0;
            targetMaxSpeed = 0;
        }
        else if (obstacleAhead && vehicleAhead != null) {
            double safeDist = (me.getLength() / 2.0) + (vehicleAhead.getLength() / 2.0);
            boolean canWeave = false;

            // 🚨 SỬA TẠI ĐÂY: Chỉ tự lách làn khi khoảng cách < 70px (chờ xe trước dạt không kịp)
            if (!isInsideIntersection && minDistance < 70.0) {
                if (myLane == 1) {
                    if (!laneBlocked[0]) { me.changeLane(0); canWeave = true; }
                    else if (!laneBlocked[2]) { me.changeLane(2); canWeave = true; }
                } else if (myLane == 0) {
                    if (!laneBlocked[1]) { me.changeLane(1); canWeave = true; }
                    else if (!laneBlocked[2]) { me.changeLane(2); canWeave = true; }
                } else if (myLane == 2) {
                    if (!laneBlocked[1]) { me.changeLane(1); canWeave = true; }
                    else if (!laneBlocked[0]) { me.changeLane(0); canWeave = true; }
                }
            }

            // Nếu xe trước chưa kịp dạt ra mà mình cũng không lách được (canWeave = false)
            // Hoặc mình đang kiên nhẫn chờ nó dạt (từ 70px đến 120px)
            if (!canWeave) {
                if (minDistance <= safeDist + 8.0) {
                    targetAcceleration = -5.0; // Phanh cháy lốp tránh đâm
                    targetMaxSpeed = 0;
                } else if (minDistance <= safeDist + 40.0) {
                    targetAcceleration = -1.0; // Rà phanh đi chậm lại chờ xe kia dạt
                    targetMaxSpeed = vehicleAhead.getSpeed();
                } else {
                    targetAcceleration = 0.0; // Giữ đều ga từ xa
                    targetMaxSpeed = me.getBaseMaxSpeed();
                }
            } else {
                // Đang lách thì rà phanh một chút cho an toàn, lách xong thốc ga
                if (minDistance <= safeDist + 15.0) {
                    targetAcceleration = -3.0;
                    targetMaxSpeed = vehicleAhead.getSpeed();
                } else {
                    targetAcceleration = 0.0;
                    targetMaxSpeed = Math.max(vehicleAhead.getSpeed() + 1.0, me.getBaseMaxSpeed());
                }
            }
        }
        // =========================================================================
        // 🚀 PHẦN 4: TRƯỜNG LỰC BẢO VỆ TỪ XA CHỐNG DEADLOCK TỐI THƯỢNG
        // =========================================================================
        for (Vehicle other : allVehicles) {
            if (other == me) continue;

            double dx = other.getX() - me.getX();
            double dy = other.getY() - me.getY();
            double forwardDist = dx * carDirX + dy * carDirY;
            double sideDist = dx * (-carDirY) + dy * carDirX;

            // Bơm căng hitbox chiều dọc và ngang để chặn từ xa
            double safeLength = (me.getLength() / 2.0) + (other.getLength() / 2.0) + 15.0;
            double safeWidth = (me.getWidth() / 2.0) + (other.getWidth() / 2.0) + 8.0;

            // 🚨 BẢN VÁ LỖI LỤNG HITBOX: Phải xét bắt đầu từ đuôi xe mình trở đi
            double backBuffer = - (me.getLength() / 2.0);

            if (forwardDist > backBuffer && forwardDist < safeLength && Math.abs(sideDist) < safeWidth) {
                double otherDirX = Math.cos(Math.toRadians(other.getAngle()));
                double otherDirY = Math.sin(Math.toRadians(other.getAngle()));
                double dotP = (carDirX * otherDirX) + (carDirY * otherDirY);

                boolean shouldIYield = false;

                if (dotP > 0.5) {
                    // Nếu đè hình vào bất cứ vị trí nào từ giữa thân hắt lên mũi xe
                    if (forwardDist > backBuffer) shouldIYield = true;
                } else {
                    if (other.getSpeed() > 0.5) {
                        if (System.identityHashCode(me) < System.identityHashCode(other)) {
                            shouldIYield = true;
                        }
                    }
                }

                if (shouldIYield) {
                    targetAcceleration = -8.0; // Ép phanh khẩn cấp lực max
                    targetMaxSpeed = 0;
                    break;
                }
            }
        }

        if (targetMaxSpeed <= 0 && me.getSpeed() > 0) me.setMaxSpeed(0);
        else me.setMaxSpeed(targetMaxSpeed);
        me.setAcceleration(targetAcceleration);
    }
}