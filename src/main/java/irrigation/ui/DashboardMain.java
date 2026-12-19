package irrigation.ui;

import irrigation.model.ActionLog;
import java.awt.Desktop;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.net.BindException;
import java.net.URI;
import java.nio.file.Path;

/**
 * Starts the web dashboard and opens it in the browser.
 *
 * <p>Usage: {@code DashboardMain [port]} (default: 8080, or the next free port after it)
 */
public final class DashboardMain {

    private static final int DEFAULT_PORT = 8080;
    private static final int PORTS_TO_TRY = 20;

    private DashboardMain() { }

    /**
     * Starts the dashboard. The program runs until it is ended with Ctrl+C.
     *
     * @param args optional: the port
     * @throws IOException if no port is free
     */
    public static void main(String[] args) throws IOException {
        // Same as in irrigation.Main: turn on "assert checkRep();" before the classes are loaded.
        DashboardMain.class.getClassLoader().setDefaultAssertionStatus(true);

        DashboardServer server = open(args.length > 0 ? Integer.parseInt(args[0]) : DEFAULT_PORT);
        server.start();
        String url = "http://localhost:" + server.getPort();
        System.out.println("Smart Irrigation dashboard: " + url);
        System.out.println("Press Ctrl+C to end.");
        try {
            if (!GraphicsEnvironment.isHeadless() && Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(URI.create(url));
            }
        } catch (IOException | UnsupportedOperationException e) {
            System.out.println("Open the address above in your browser.");
        }
    }

    private static DashboardServer open(int firstPort) throws IOException {
        for (int port = firstPort; ; port++) {
            try {
                return new DashboardServer(port, Path.of("rules"), new ActionLog(System.out));
            } catch (BindException e) {
                if (port >= firstPort + PORTS_TO_TRY) {
                    throw e;
                }
            }
        }
    }
}
