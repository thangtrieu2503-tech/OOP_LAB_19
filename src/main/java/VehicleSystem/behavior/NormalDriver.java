package VehicleSystem.behavior;

import VehicleSystem.vehicle.Vehicle;
import MapSystem.light.LightState;
import MapSystem.light.TrafficController;

import java.util.List;

public class NormalDriver implements DrivingStrategy {

    private void handleYielding(Vehicle me) {
        if (!me.isRequestedToYield()) return;
        int myLane = me.getCurrentLane();
        if (myLane > 0) me.changeLane(myLane - 1);
        else if (myLane < 2) me.changeLane(myLane + 1);
        me.setRequestedToYield(false);
    }

    @Override
    public void drive(Vehicle me, List<Vehicle> allVehicles) {
        handleYielding(me);

        double targetAcceleration = 0.04;
        double targetMaxSpeed = me.getBaseMaxSpeed();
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
        // 🚀 PHẦN 1: NORMAL - DỪNG CHỜ ĐÈN ĐỎ
        // =========================================================================
        boolean isStoppingForLight = false;
        double stopLine = boxSize + (me.getLength() / 2.0);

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
                    if (distToNode <= stopLine + 80.0) {
                        isStoppingForLight = true;
                        if (distToNode <= stopLine + 40.0) {
                            targetAcceleration = -3.0;
                            targetMaxSpeed = 0;
                        } else {
                            targetAcceleration = -0.5;
                            targetMaxSpeed = me.getBaseMaxSpeed() * 0.3;
                        }
                    }
                }
            }
        }

        // =========================================================================
        // 🚀 PHẦN 2: RADAR, BẢNG ĐẾM XE & QUÉT LÀN CẢN
        // =========================================================================
        boolean obstacleAhead = false;
        boolean mustYieldAtIntersection = false;
        double minDistance = Double.MAX_VALUE;
        Vehicle vehicleAhead = null;
        int myLane = me.getCurrentLane();

        boolean[] laneBlocked = {false, false, false};
        int[] laneDensity = {0, 0, 0}; // Mảng đếm số lượng xe trên từng làn

        for (Vehicle other : allVehicles) {
            if (other == me) continue;

            double dx = other.getX() - me.getX();
            double dy = other.getY() - me.getY();
            double dist = Math.sqrt(dx * dx + dy * dy);
            if (dist > 250.0) continue; // Mở rộng radar để đếm xe xa hơn

            double otherDirX = Math.cos(Math.toRadians(other.getAngle()));
            double otherDirY = Math.sin(Math.toRadians(other.getAngle()));
            double directionDotProduct = (carDirX * otherDirX) + (carDirY * otherDirY);

            // Bỏ qua hoàn toàn xe đi ngược chiều
            if (directionDotProduct < -0.5) continue;

            double forwardDist = dx * carDirX + dy * carDirY;
            double sideDist = dx * (-carDirY) + dy * carDirX;
            double angleDiff = Math.abs(me.getAngle() - other.getAngle());
            boolean isSameDirection = (angleDiff < 45 || angleDiff > 315);

            // 1. CẬP NHẬT ĐẾM MẬT ĐỘ XE TRÊN LÀN (Load Balancing)
            if (isSameDirection && forwardDist > -20.0 && forwardDist < 200.0) {
                int otherLane = other.getCurrentLane();
                if (otherLane >= 0 && otherLane < 3) {
                    laneDensity[otherLane]++;

                    // Nếu xe đó ở quá gần (dưới 80px), đánh dấu làn đó đang bị chặn cứng
                    if (forwardDist < 80.0) {
                        laneBlocked[otherLane] = true;
                    }
                }
            }

            // 2. BẮT VẬT CẢN CHIẾU THẲNG TẠI LÀN ĐANG ĐI
            if (isSameDirection && forwardDist > 0 && forwardDist < 80.0) {
                double lateralSafe = (me.getWidth() / 2.0) + (other.getWidth() / 2.0) + 4.0;
                if (Math.abs(sideDist) < lateralSafe) {
                    if (forwardDist < minDistance) {
                        minDistance = forwardDist;
                        obstacleAhead = true;
                        vehicleAhead = other;
                    }
                }
            }

            // 3. LUẬT NHƯỜNG ĐƯỜNG NGÃ TƯ (Ngẫu nhiên HashCode & Phân cấp)
            if (me.getTargetNode() != null && me.getTargetNode() == other.getTargetNode()) {
                if (distToNode < 80.0 && dist < 60.0) {
                    // Cực kỳ quan trọng: Bỏ qua xe đang đỗ (kể cả gần sát nhau)
                    if (other.getSpeed() > 0.5) {
                        int myPriority = getTurnPriority(me);
                        int otherPriority = getTurnPriority(other);
                        boolean shouldYield = false;

                        if (myPriority < otherPriority) shouldYield = true;
                            // Phân cấp bằng ID ngẫu nhiên nếu cùng độ ưu tiên
                        else if (myPriority == otherPriority && System.identityHashCode(me) < System.identityHashCode(other)) {
                            shouldYield = true;
                        }

                        if (shouldYield) {
                            mustYieldAtIntersection = true;
                            minDistance = Math.min(minDistance, dist);
                        }
                    }
                }
            }
        }

        // =========================================================================
        // 🚀 PHẦN 3: LÁCH LÀN THÔNG MINH (THEO MẬT ĐỘ & HƯỚNG RẼ)
        // =========================================================================
        if (mustYieldAtIntersection) {
            targetAcceleration = -3.0;
            targetMaxSpeed = 0;
            me.stuckTime = 0;
        }
        else {
            boolean isChangingLane = false;

            // XÁC ĐỊNH LÀN LÝ TƯỞNG THEO HƯỚNG RẼ
            int desiredLane = myLane;
            if (me.getTurnDirection() != null) {
                if (me.getTurnDirection() == Vehicle.TurnDirection.LEFT) desiredLane = 0; // Ưu tiên rẽ trái: Làn 0
                else if (me.getTurnDirection() == Vehicle.TurnDirection.RIGHT) desiredLane = 2; // Ưu tiên rẽ phải: Làn 2
            }

            // NẾU CÒN CÁCH XA NGÃ TƯ (>50px) VÀ KHÔNG ĐANG TRONG NGÃ TƯ -> TÌM CÁCH SANG LÀN
            if (!isInsideIntersection && distToNode > 50.0) {
                if (me.getTurnDirection() == Vehicle.TurnDirection.STRAIGHT || me.getTurnDirection() == null) {
                    // NẾU ĐI THẲNG: Lách sang làn ít xe nhất (Cân bằng tải)
                    int bestLane = myLane;
                    int minDensity = laneDensity[myLane];

                    for (int i = 0; i < 3; i++) {
                        if (!laneBlocked[i] && laneDensity[i] < minDensity) {
                            bestLane = i;
                            minDensity = laneDensity[i];
                        }
                    }
                    if (bestLane != myLane) {
                        me.changeLane(bestLane);
                        isChangingLane = true;
                    }
                } else {
                    // NẾU RẼ: Ép dần về làn rẽ ưu tiên (0 hoặc 2) nếu không bị chặn
                    if (myLane != desiredLane && !laneBlocked[desiredLane]) {
                        me.changeLane(desiredLane);
                        isChangingLane = true;
                    }
                }
            }

            // NẾU BỊ CẢN PHÍA TRƯỚC MÀ CHƯA KỊP SANG LÀN -> PHẢI PHANH
            if (obstacleAhead && vehicleAhead != null) {
                double safeDist = (me.getLength() / 2.0) + (vehicleAhead.getLength() / 2.0);

                if (minDistance <= safeDist + 5.0) {
                    targetAcceleration = -5.0; // Phanh cháy lốp
                    targetMaxSpeed = 0;
                } else if (minDistance <= safeDist + 25.0) {
                    if (isChangingLane) {
                        targetAcceleration = 0.0;
                        targetMaxSpeed = vehicleAhead.getSpeed();
                    } else {
                        targetAcceleration = -2.0;
                        targetMaxSpeed = vehicleAhead.getSpeed();
                    }
                } else if (minDistance <= safeDist + 50.0) {
                    targetAcceleration = -0.5;
                    targetMaxSpeed = vehicleAhead.getSpeed() + 1.0;
                }
            }
        }

        if (isStoppingForLight && distToNode <= stopLine + 40.0) {
            targetMaxSpeed = 0;
            targetAcceleration = -3.0;
        }

        // =========================================================================
        // 🚀 PHẦN 4: CHỐNG ĐÈ HÌNH XUYÊN TƯỜNG (DEADLOCK BUSTER)
        // =========================================================================
        for (Vehicle other : allVehicles) {
            if (other == me) continue;

            double dx = other.getX() - me.getX();
            double dy = other.getY() - me.getY();
            double forwardDist = dx * carDirX + dy * carDirY;
            double sideDist = dx * (-carDirY) + dy * carDirX;

            double safeLength = (me.getLength() / 2.0) + (other.getLength() / 2.0) + 1.0;
            double safeWidth = (me.getWidth() / 2.0) + (other.getWidth() / 2.0) + 1.0;

            if (Math.abs(forwardDist) < safeLength && Math.abs(sideDist) < safeWidth) {
                double otherDirX = Math.cos(Math.toRadians(other.getAngle()));
                double otherDirY = Math.sin(Math.toRadians(other.getAngle()));
                double dotP = (carDirX * otherDirX) + (carDirY * otherDirY);

                boolean shouldIYield = false;

                if (dotP > 0.5) {
                    if (forwardDist > 0) shouldIYield = true;
                } else {
                    if (other.getSpeed() > 0.5) {
                        if (System.identityHashCode(me) < System.identityHashCode(other)) shouldIYield = true;
                    }
                }

                if (shouldIYield) {
                    targetAcceleration = -5.0;
                    targetMaxSpeed = 0;
                    break;
                }
            }
        }

        if (targetMaxSpeed <= 0 && me.getSpeed() > 0) me.setMaxSpeed(0);
        else me.setMaxSpeed(targetMaxSpeed);
        me.setAcceleration(targetAcceleration);
    }

    private int getTurnPriority(Vehicle v) {
        if (v.getTurnDirection() == null) return 2;
        switch (v.getTurnDirection()) {
            case RIGHT: return 3;
            case STRAIGHT: return 2;
            case LEFT: return 1;
            default: return 0;
        }
    }
}