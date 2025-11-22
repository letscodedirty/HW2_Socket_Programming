import java.io.*;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 사용자 정보 관리 클래스
 * - users.txt 파일을 이용해 영구 저장(Persistence) 구현
 * - 비밀번호 보안을 위해 SHA-256 해시와 Salt를 적용함
 */
public class UserManager {

    private static final String FILE_NAME = "users.txt";
    
    // 빈번한 파일 I/O를 줄이기 위해 메모리에 유저 정보를 캐싱해둠
    private static Map<String, UserData> users = new ConcurrentHashMap<>();

    // 클래스 로드 시 파일에서 유저 정보를 한 번 읽어옴
    static {
        loadUsers();
    }

    /**
     * 회원가입 처리 (Thread-safe)
     * 동시 가입 요청 시 데이터 꼬임 방지를 위해 synchronized 사용
     */
    public static synchronized boolean register(String id, String password, String name, String email) {
        if (users.containsKey(id)) {
            return false; // 중복 ID 방지
        }

        // 보안: 비밀번호를 평문으로 저장하지 않고 Salt를 추가해 해싱함 [cite: 32]
        String salt = generateSalt();
        String hashedPassword = hashPassword(password, salt);

        // 메모리에 등록
        UserData newUser = new UserData(id, salt, hashedPassword, name, email);
        users.put(id, newUser);

        // 파일에 추가 저장 (서버 재시작 시 데이터 유지를 위함)
        saveUserToFile(newUser);
        
        return true;
    }

    /**
     * 로그인 인증 처리
     */
    public static boolean login(String id, String password) {
        UserData user = users.get(id);
        if (user == null) {
            return false; // 존재하지 않는 ID
        }

        // 저장된 Salt를 꺼내 입력받은 비밀번호를 똑같이 해싱해서 비교
        String inputHashed = hashPassword(password, user.salt);

        return user.hashedPassword.equals(inputHashed);
    }

    // --- 내부 유틸리티 메소드 ---

    // users.txt 파일 로딩
    private static void loadUsers() {
        File file = new File(FILE_NAME);
        if (!file.exists()) return;

        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = br.readLine()) != null) {
                // CSV 포맷: ID,Salt,Hash,Name,Email
                String[] parts = line.split(",");
                if (parts.length == 5) {
                    UserData u = new UserData(parts[0], parts[1], parts[2], parts[3], parts[4]);
                    users.put(parts[0], u);
                }
            }
            System.out.println("Loaded " + users.size() + " users from file.");
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    // 파일에 유저 정보 한 줄 추가 (Append 모드)
    private static void saveUserToFile(UserData user) {
        try (PrintWriter pw = new PrintWriter(new FileWriter(FILE_NAME, true))) {
            pw.println(user.id + "," + user.salt + "," + user.hashedPassword + "," + user.name + "," + user.email);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    // 랜덤 Salt 생성 (보안 강화용)
    private static String generateSalt() {
        SecureRandom random = new SecureRandom();
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        return Base64.getEncoder().encodeToString(salt);
    }

    // SHA-256 해시 함수
    private static String hashPassword(String password, String salt) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(salt.getBytes()); // Salt를 먼저 넣고
            byte[] hashedPassword = md.digest(password.getBytes()); // 비밀번호를 섞어 해싱
            return Base64.getEncoder().encodeToString(hashedPassword);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    // 유저 데이터 VO (Value Object)
    private static class UserData {
        String id;
        String salt;
        String hashedPassword;
        String name;
        String email;

        public UserData(String id, String salt, String hashedPassword, String name, String email) {
            this.id = id;
            this.salt = salt;
            this.hashedPassword = hashedPassword;
            this.name = name;
            this.email = email;
        }
    }
}