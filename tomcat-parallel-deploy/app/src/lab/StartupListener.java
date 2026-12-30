package lab;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;

/** 앱이 뜨는 데 걸리는 시간을 흉내 내고, 기동에 실패하는 버전을 재현한다. */
@WebListener
public class StartupListener implements ServletContextListener {

    @Override
    public void contextInitialized(ServletContextEvent event) {
        try {
            Thread.sleep(Long.parseLong(System.getenv("STARTUP_DELAY_MS")));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (getClass().getResource("/fail-on-start") != null) {
            throw new IllegalStateException("일부러 기동에 실패한 버전입니다.");
        }
    }
}
