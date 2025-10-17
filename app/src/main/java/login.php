<?php
header("Content-Type: application/json; charset=UTF-8");
header("Access-Control-Allow-Origin: *");
header("Access-Control-Allow-Methods: POST");
header("Access-Control-Allow-Headers: Content-Type, Access-Control-Allow-Headers, Authorization, X-Requested-With");

// 資料庫連線參數
$servername = "120.126.17.218";
$username = "api_user";
$password = "MyStrongPassword123!";
$dbname = "guardiandrive";

// 建立連線
$conn = new mysqli($servername, $username, $password, $dbname);

// 檢查連線
if ($conn->connect_error) {
    echo json_encode(["status" => "error", "message" => "連線失敗: " . $conn->connect_error]);
    exit();
}

// 從 POST 請求中取得資料
$email = $_POST['email'] ?? '';
$password = $_POST['password'] ?? '';

// 檢查欄位是否為空
if (empty($email) || empty($password)) {
    echo json_encode(["status" => "error", "message" => "請提供電子郵件和密碼"]);
    exit();
}

// 使用預處理語句來防止 SQL 隱碼攻擊
$sql = "SELECT * FROM users WHERE email = ? AND password = ?";
$stmt = $conn->prepare($sql);
$stmt->bind_param("ss", $email, $password);
$stmt->execute();
$result = $stmt->get_result();

if ($result->num_rows > 0) {
    // 登入成功
    echo json_encode(["status" => "success", "message" => "登入成功"]);
} else {
    // 登入失敗
    echo json_encode(["status" => "error", "message" => "電子郵件或密碼錯誤"]);
}

$stmt->close();
$conn->close();
?>