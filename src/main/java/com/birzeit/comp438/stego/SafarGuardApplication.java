package com.birzeit.comp438.stego;

import com.birzeit.comp438.stego.config.AppConfig;
import com.birzeit.comp438.stego.controller.HomeController;
import com.birzeit.comp438.stego.controller.StegoController;
import com.birzeit.comp438.stego.controller.WatermarkController;
import com.birzeit.comp438.stego.http.Router;
import com.birzeit.comp438.stego.service.LsbSteganographyService;
import com.birzeit.comp438.stego.service.ResultStore;
import com.birzeit.comp438.stego.service.WatermarkService;
import com.birzeit.comp438.stego.template.TemplateEngine;
import com.sun.net.httpserver.HttpServer;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;

public final class SafarGuardApplication {

    public static void main(String[] args) throws IOException {
        AppConfig config = new AppConfig();

        ImageIO.setUseCache(false);

        LsbSteganographyService stegoService = new LsbSteganographyService();
        WatermarkService watermarkService = new WatermarkService();
        ResultStore resultStore = new ResultStore();
        TemplateEngine templates = new TemplateEngine(config.templateCache());

        HomeController homeController =
                new HomeController(resultStore, watermarkService, templates);
        StegoController stegoController =
                new StegoController(stegoService, resultStore, templates);
        WatermarkController watermarkController =
                new WatermarkController(watermarkService, stegoService, resultStore, templates);

        Router router = new Router(homeController, stegoController,
                watermarkController, templates, config);

        int port = allowOverride(config.serverPort(), args);
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", router);
        // A small pool keeps concurrent uploads from blocking one another.
        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();

        System.out.println();
        System.out.println("  " + config.applicationName() + " is running (plain Java, no Spring)");
        System.out.println("  Open:  http://localhost:" + port + "/");
        System.out.println("  Stop:  Ctrl+C");
        System.out.println();

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("Shutting down SafarGuard ...");
            server.stop(0);
        }));
    }

    /** Lets {@code --server.port=9090} override the properties file. */
    private static int allowOverride(int configured, String[] args) {
        for (String arg : args) {
            if (arg.startsWith("--server.port=")) {
                try {
                    return Integer.parseInt(arg.substring("--server.port=".length()).trim());
                } catch (NumberFormatException ignored) {
                    // Keep the configured value.
                }
            }
        }
        return configured;
    }
}
