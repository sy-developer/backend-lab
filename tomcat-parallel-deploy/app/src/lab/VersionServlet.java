package lab;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.InetAddress;

/** 어느 서버의 어느 버전이 답했는지 알려 준다. 예: tomcat1 20261230120000 */
@WebServlet("/")
public class VersionServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        if (request.getParameter("login") != null) {
            request.getSession();
        }
        sleep(request.getParameter("delayMs"));

        // Tomcat이 배포할 때 받은 버전(app##버전)을 앱에 알려 주는 값
        Object version = getServletContext().getAttribute("org.apache.catalina.webappVersion");
        response.setContentType("text/plain;charset=UTF-8");
        response.getWriter().println(InetAddress.getLocalHost().getHostName() + " " + version);
    }

    /** 처리에 시간이 걸리는 요청을 흉내 낸다. */
    private static void sleep(String delayMs) {
        if (delayMs == null) {
            return;
        }
        try {
            Thread.sleep(Long.parseLong(delayMs));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
