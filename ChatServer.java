import java.io.IOException;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Map;
import java.util.Scanner;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 멀티스레드 채팅 서버
 * - 사용자 로그인/회원가입 처리 (UserManager 연동)
 * - 전체 채팅(Broadcast) 및 귓속말(Whisper) 기능 지원
 */
public class ChatServer {

    // 접속한 클라이언트들을 관리하는 맵 (Thread-safe한 ConcurrentHashMap 사용)
    // Key: UserID, Value: 클라이언트에게 메시지를 보낼 PrintWriter
    private static Map<String, PrintWriter> clients = new ConcurrentHashMap<>();

    public static void main(String[] args) throws Exception {
        System.out.println("The chat server is running...");
        
        // 스레드 풀 생성: 최대 500명까지 동시 접속 처리 가능하도록 설정
        ExecutorService pool = Executors.newFixedThreadPool(500);
        
        try (ServerSocket listener = new ServerSocket(59001)) {
            while (true) {
                // 클라이언트 접속 시마다 새로운 스레드(Handler)를 할당해 실행
                pool.execute(new Handler(listener.accept()));
            }
        }
    }

    /**
     * 클라이언트 통신을 담당하는 핸들러 (Runnable)
     */
    private static class Handler implements Runnable {
        private String name;
        private Socket socket;
        private Scanner in;
        private PrintWriter out;

        public Handler(Socket socket) {
            this.socket = socket;
        }

        public void run() {
            try {
                in = new Scanner(socket.getInputStream());
                out = new PrintWriter(socket.getOutputStream(), true);

                // ------------------------------------------------------------
                // [STEP 1] 인증 프로세스 (로그인 전까지 채팅방 입장 불가)
                // ------------------------------------------------------------
                while (true) {
                    out.println("REQ_LOGIN"); // 클라이언트에게 로그인 요청 신호 전송
                    
                    if (!in.hasNextLine()) return; // 연결 끊김 체크
                    String input = in.nextLine();

                    // 클라이언트가 보낸 명령어 파싱 (공백 기준 분리)
                    // 예: "/login alice 1234" 또는 "/register alice 1234 Alice Kim..."
                    String[] tokens = input.split("\\s+");

                    // 1. 회원가입 요청 처리
                    if (input.startsWith("/register") && tokens.length >= 5) {
                        String id = tokens[1];
                        String pw = tokens[2];
                        String name = tokens[3];
                        String email = tokens[4];

                        // UserManager를 통해 파일에 유저 정보 저장 (비밀번호 암호화 포함)
                        if (UserManager.register(id, pw, name, email)) {
                            out.println("REG_SUCCESS"); 
                        } else {
                            out.println("REG_FAIL 이미 존재하는 ID입니다.");
                        }

                    } 
                    // 2. 로그인 요청 처리
                    else if (input.startsWith("/login") && tokens.length >= 3) {
                        String id = tokens[1];
                        String pw = tokens[2];

                        // ID/PW 검증
                        if (UserManager.login(id, pw)) {
                            // 중복 접속 방지 로직
                            synchronized (clients) {
                                if (clients.containsKey(id)) {
                                    out.println("LOGIN_FAIL 이미 접속 중인 ID입니다.");
                                    continue;
                                }
                                clients.put(id, out); // 접속 성공 시 맵에 등록
                            }
                            
                            this.name = id;
                            out.println("LOGIN_SUCCESS " + name); // 클라이언트에게 성공 알림
                            break; // 인증 루프 탈출 -> 채팅 시작
                        } else {
                            out.println("LOGIN_FAIL 아이디 또는 비밀번호가 틀립니다.");
                        }
                    } else {
                        out.println("LOGIN_FAIL 잘못된 명령어 형식입니다.");
                    }
                }
                
                // ------------------------------------------------------------
                // [STEP 2] 채팅방 입장 및 메시지 처리
                // ------------------------------------------------------------

                // 입장 알림 (현재 접속 중인 모든 사람에게 전송)
                for (PrintWriter writer : clients.values()) {
                    writer.println("MESSAGE " + name + " 님이 입장하셨습니다.");
                }

                // 메시지 수신 루프
                while (true) {
                    if (!in.hasNextLine()) return;
                    String input = in.nextLine();
                    
                    if (input.toLowerCase().startsWith("/quit")) {
                        return;
                    }

                    // 귓속말 기능 구현: </TargetID> Message 형태인지 확인
                    if (input.startsWith("</")) {
                        int endTagIndex = input.indexOf(">");
                        
                        // 태그 형식이 올바른 경우
                        if (endTagIndex != -1) {
                            String targetName = input.substring(2, endTagIndex); // 타겟 ID 추출
                            String message = input.substring(endTagIndex + 1);   // 실제 메시지 내용
                            
                            PrintWriter targetOut = clients.get(targetName);
                            
                            if (targetOut != null) {
                                // 타겟 유저에게만 전송 (Unicast)
                                targetOut.println("MESSAGE (귓속말) " + name + ": " + message);
                                // 보낸 사람(나)에게도 확인 메시지 전송
                                out.println("MESSAGE (to " + targetName + ") " + message);
                            } else {
                                out.println("MESSAGE Server: " + targetName + " 님을 찾을 수 없습니다.");
                            }
                        }
                    } else {
                        // 일반 채팅: 접속한 모든 유저에게 전송 (Broadcast)
                        for (PrintWriter writer : clients.values()) {
                            writer.println("MESSAGE " + name + ": " + input);
                        }
                    }
                }
            } catch (Exception e) {
                System.out.println(e);
            } finally {
                // 클라이언트 접속 종료 시 정리 작업
                if (name != null) {
                    System.out.println(name + " is leaving");
                    clients.remove(name); // 목록에서 제거
                    for (PrintWriter writer : clients.values()) {
                        writer.println("MESSAGE " + name + " 님이 퇴장하셨습니다.");
                    }
                }
                try { socket.close(); } catch (IOException e) {}
            }
        }
    }
}