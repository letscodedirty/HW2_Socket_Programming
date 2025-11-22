import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.net.Socket;
import java.util.Scanner;
import javax.swing.*;

/**
 * 채팅 클라이언트 (GUI)
 * - Swing을 이용한 GUI 구현 (로그인 창, 채팅 창)
 * - [cite_start]serverinfo.dat 설정 파일 로딩 [cite: 24]
 */
public class ChatClient {

    private String serverAddress;
    private int serverPort = 59001; // 기본 포트
    private Scanner in;
    private PrintWriter out;
    
    // --- 메인 채팅 화면 컴포넌트 ---
    private JFrame chatFrame = new JFrame("Chat Room");
    private JTextField textField = new JTextField(50);
    private JTextArea messageArea = new JTextArea(16, 50);
    
    private String myId; // 현재 로그인한 내 ID

    public ChatClient() {
        // 프로그램 시작 시 설정 파일(serverinfo.dat)을 먼저 읽어옴
        loadServerInfo();

        // 채팅방 GUI 초기화 (로그인 전에는 숨김 상태)
        textField.setEditable(false);
        messageArea.setEditable(false);
        chatFrame.getContentPane().add(textField, BorderLayout.SOUTH);
        chatFrame.getContentPane().add(new JScrollPane(messageArea), BorderLayout.CENTER);
        chatFrame.pack();
        chatFrame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        // 엔터 키 입력 시 메시지 전송 이벤트 처리
        textField.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                out.println(textField.getText()); // 서버로 메시지 전송
                textField.setText(""); // 입력창 비우기
            }
        });
    }

    // serverinfo.dat 파일에서 접속 정보를 읽어오는 메소드
    private void loadServerInfo() {
        File file = new File("serverinfo.dat");
        if (file.exists()) {
            try (Scanner sc = new Scanner(file)) {
                if (sc.hasNextLine()) {
                    String line = sc.nextLine();
                    // 포트 번호가 포함된 경우 (IP:Port) 분리 처리
                    if(line.contains(":")) {
                        String[] parts = line.split(":");
                        serverAddress = parts[0];
                        serverPort = Integer.parseInt(parts[1]);
                    } else {
                        serverAddress = line.trim();
                    }
                    System.out.println("Loaded server info: " + serverAddress + ":" + serverPort);
                    return;
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        // 파일이 없거나 읽기 실패 시 로컬호스트를 기본값으로 사용
        serverAddress = "127.0.0.1"; 
    }

    // 클라이언트의 메인 로직
    private void run() throws IOException {
        // try-with-resources 구문: 소켓 사용 후 자동으로 close() 하여 리소스 누수 방지
        try (Socket socket = new Socket(serverAddress, serverPort)) {
            in = new Scanner(socket.getInputStream());
            out = new PrintWriter(socket.getOutputStream(), true);

            while (in.hasNextLine()) {
                String line = in.nextLine();

                if (line.startsWith("REQ_LOGIN")) {
                    // 서버 연결 직후, 로그인 요청이 오면 로그인 창을 띄움
                    showLoginDialog();
                } 
                else if (line.startsWith("MESSAGE")) {
                    // 일반 채팅 및 귓속말 메시지 수신 및 출력
                    messageArea.append(line.substring(8) + "\n");
                    // 스크롤을 자동으로 맨 아래로 이동
                    messageArea.setCaretPosition(messageArea.getDocument().getLength());
                }
            }
        } finally {
            chatFrame.setVisible(false);
            chatFrame.dispose();
        }
    }

    // 로그인/회원가입을 위한 모달 다이얼로그
    private void showLoginDialog() {
        JDialog loginDialog = new JDialog(chatFrame, "Login", true); // Modal=true: 이 창이 닫혀야 진행됨
        loginDialog.setLayout(new GridLayout(3, 2));
        
        JTextField idField = new JTextField();
        JPasswordField pwField = new JPasswordField();
        JButton loginBtn = new JButton("Login");
        JButton registerBtn = new JButton("Register");

        loginDialog.add(new JLabel("ID:"));
        loginDialog.add(idField);
        loginDialog.add(new JLabel("PW:"));
        loginDialog.add(pwField);
        loginDialog.add(loginBtn);
        loginDialog.add(registerBtn);

        loginDialog.pack();
        loginDialog.setLocationRelativeTo(null); // 화면 중앙에 표시

        // [Login 버튼 이벤트]
        loginBtn.addActionListener(e -> {
            String id = idField.getText().trim();
            String pw = new String(pwField.getPassword()).trim();
            if(id.isEmpty() || pw.isEmpty()) return;

            // 서버에 로그인 명령어 전송
            out.println("/login " + id + " " + pw);
            
            // 서버 응답 대기 (Blocking)
            if(in.hasNextLine()) {
                String response = in.nextLine();
                
                if(response.startsWith("LOGIN_SUCCESS")) {
                    myId = id;
                    
                    // 로그인 성공 시: 다이얼로그를 닫고 메인 채팅창을 활성화함
                    chatFrame.setTitle("Chatter - " + myId);
                    chatFrame.setVisible(true);   
                    textField.setEditable(true);  
                    
                    loginDialog.dispose(); // 다이얼로그 종료
                } else if (response.startsWith("LOGIN_FAIL")) {
                    JOptionPane.showMessageDialog(loginDialog, response.substring(11));
                }
            }
        });

        // [Register 버튼 이벤트] 회원가입 창 열기
        registerBtn.addActionListener(e -> {
            showRegisterDialog(loginDialog);
        });

        loginDialog.setVisible(true); 
    }

    // 회원가입 다이얼로그
    private void showRegisterDialog(JDialog parent) {
        JDialog regDialog = new JDialog(parent, "Register", true);
        regDialog.setLayout(new GridLayout(5, 2));

        JTextField idField = new JTextField();
        JPasswordField pwField = new JPasswordField();
        JTextField nameField = new JTextField();
        JTextField emailField = new JTextField();
        JButton submitBtn = new JButton("Submit");

        regDialog.add(new JLabel("ID:"));      regDialog.add(idField);
        regDialog.add(new JLabel("PW:"));      regDialog.add(pwField);
        regDialog.add(new JLabel("Name:"));    regDialog.add(nameField);
        regDialog.add(new JLabel("Email:"));   regDialog.add(emailField);
        regDialog.add(new JLabel(""));         regDialog.add(submitBtn);

        regDialog.pack();
        regDialog.setLocationRelativeTo(parent);

        submitBtn.addActionListener(e -> {
            String id = idField.getText().trim();
            String pw = new String(pwField.getPassword()).trim();
            String name = nameField.getText().trim();
            String email = emailField.getText().trim();

            if(id.isEmpty() || pw.isEmpty()) {
                JOptionPane.showMessageDialog(regDialog, "ID와 PW는 필수 입력값입니다.");
                return;
            }

            // 서버에 회원가입 명령어 전송
            out.println("/register " + id + " " + pw + " " + name + " " + email);

            // 서버 응답 확인
            if(in.hasNextLine()) {
                String response = in.nextLine();
                if(response.startsWith("REG_SUCCESS")) {
                    JOptionPane.showMessageDialog(regDialog, "회원가입 성공! 로그인해주세요.");
                    regDialog.dispose();
                } else if (response.startsWith("REG_FAIL")) {
                    JOptionPane.showMessageDialog(regDialog, response.substring(9));
                }
            }
        });

        regDialog.setVisible(true);
    }

    public static void main(String[] args) throws Exception {
        ChatClient client = new ChatClient();
        client.run();
    }
}