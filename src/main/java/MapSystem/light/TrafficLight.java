package MapSystem.light;

import MapSystem.math.Vector2D;

// Class trừu tượng (khung xương cốt lõi). Sẽ không có new TrafficLight()
// mà chỉ dùng để làm lớp cha cho các loại đèn cụ thể kế thừa.
public abstract class TrafficLight {

    // Thuộc tính protected để các class con (đèn đếm ngược, đèn không số...) có thể truy cập được
    protected LightState currentState;    // Lưu trạng thái hiện tại (Xanh, Vàng, Đỏ)
    protected double internalTimer;       // Bộ đếm thời gian ngầm bên trong (luôn đếm lùi dù có hiện số hay không)

    // Cài đặt thời gian sáng mặc định cho từng pha đèn (đơn vị: giây)
    protected double greenDuration = 6.0;
    protected double yellowDuration = 1.0;
    protected double redDuration = 7.0;

    // Tọa độ của cột đèn trên sa bàn (Dùng để xe đo khoảng cách phanh)
    private double x;
    private double y;

    // Hàm khởi tạo (Constructor): Bắt buộc phải chọn màu ngay khi cắm đèn xuống đường
    public TrafficLight(LightState initialState) {
        this.currentState = initialState;
        resetTimerForState(initialState); // Vừa set màu xong là nạp số giây tương ứng vào đồng hồ luôn
    }

    // Hàm trái tim của đèn: Được Engine gọi liên tục mỗi khung hình (frame)
    public void update(double deltaTime) {
        internalTimer -= deltaTime;       // Trừ lùi thời gian dựa trên thời gian thực (deltaTime)
        if (internalTimer < 0) {
            internalTimer = 0;            // Chặn đứng tại 0, không cho đồng hồ chạy xuống số âm gây lỗi logic
        }
    }

    // Nạp lại số giây chuẩn cho bộ đếm khi đèn vừa được đổi màu
    public void resetTimerForState(LightState state) {
        switch (state) {
            case GREEN:
                internalTimer = greenDuration;
                break;
            case YELLOW:
                internalTimer = yellowDuration;
                break;
            case RED:
                internalTimer = redDuration;
                break;
        }
    }

    // Chế độ thủ công (Manual Mode): Ép đèn đổi màu tuần tự khi người dùng click chuột
    public void forceSwitchState() {
        switch (currentState) {
            case GREEN:
                setCurrentState(LightState.YELLOW); // Xanh -> Vàng
                break;
            case YELLOW:
                setCurrentState(LightState.RED);    // Vàng -> Đỏ
                break;
            case RED:
                setCurrentState(LightState.GREEN);  // Đỏ -> Xanh
                break;
        }
    }

    // Lấy trạng thái hiện tại (Để phần AI của Xe gọi ra kiểm tra xem nên đi hay dừng)
    public LightState getCurrentState() {
        return currentState;
    }

    // Gán trạng thái mới và tự động nạp lại thời gian cho màu đó
    public void setCurrentState(LightState state) {
        this.currentState = state;
        resetTimerForState(state);
    }

    public double getInternalTimer() {
        return internalTimer;
    }

    // Các hàm Set thời gian để người dùng có thể tự chỉnh thời lượng đèn từ giao diện
    public void setGreenDuration(double greenDuration) {
        this.greenDuration = greenDuration;
    }

    public void setYellowDuration(double yellowDuration) {
        this.yellowDuration = yellowDuration;
    }

    public void setRedDuration(double redDuration) {
        this.redDuration = redDuration;
    }

    // TÍNH ĐA HÌNH: Hàm trừu tượng. Bắt buộc các class đèn con phải tự định nghĩa
    // xem sẽ hiển thị chuỗi String gì lên màn hình (Ví dụ: hiện số, hay hiện khoảng trắng)
    public abstract String getDisplayTimer();

    // Trong class TrafficLight
    // Hàm gói tọa độ x,y thành 1 Vector2D trả về cho AI Xe (Module của Phong/Vĩnh) dò đường
    public Vector2D getPosition() {
        return new Vector2D(this.x, this.y);
    }
}