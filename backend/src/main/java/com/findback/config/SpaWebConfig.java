package com.findback.config;

import java.io.IOException;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/**
 * Serves the built React app from the same origin as the API (no CORS, first-party cookies).
 *
 * <p>Hashed files under {@code /assets} are cached for a year; anything else that is not a real file and
 * not under {@code /api} or {@code /actuator} falls back to {@code index.html} so client-side routes such
 * as {@code /items/42} survive a page refresh. {@code index.html} itself is never cached, so a deploy is
 * picked up on the next navigation.
 */
@Configuration
public class SpaWebConfig implements WebMvcConfigurer {

    private final String[] locations;

    public SpaWebConfig(@Value("${findback.web.static-locations:classpath:/static/}") String[] locations) {
        this.locations = locations;
    }

    /** The resource handler ignores an empty path, so the root URL is forwarded to the app shell explicitly. */
    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("forward:/index.html");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/assets/**")
                .addResourceLocations(withSuffix("assets/"))
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
        registry.addResourceHandler("/**")
                .addResourceLocations(locations)
                .setCacheControl(CacheControl.noCache())
                .resourceChain(true)
                .addResolver(new SpaFallbackResolver());
    }

    private String[] withSuffix(String suffix) {
        String[] result = new String[locations.length];
        for (int i = 0; i < locations.length; i++) {
            result[i] = locations[i].endsWith("/") ? locations[i] + suffix : locations[i] + "/" + suffix;
        }
        return result;
    }

    static final class SpaFallbackResolver extends PathResourceResolver {

        @Override
        protected Resource getResource(String resourcePath, Resource location) throws IOException {
            boolean directory = resourcePath.isEmpty() || resourcePath.endsWith("/");
            Resource requested = location.createRelative(resourcePath);
            if (!directory && requested.exists() && requested.isReadable()) {
                return requested;
            }
            if (!isClientRoute(resourcePath)) {
                return null;
            }
            Resource index = location.createRelative("index.html");
            return index.exists() && index.isReadable() ? index : null;
        }

        /** API paths and anything that looks like a file (has an extension) must 404 rather than return HTML. */
        static boolean isClientRoute(String path) {
            if (path.startsWith("api/") || path.equals("api") || path.startsWith("actuator")) {
                return false;
            }
            String last = path.substring(path.lastIndexOf('/') + 1);
            return !last.contains(".");
        }
    }
}
