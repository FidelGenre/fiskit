package com.invoicing.application.usecase;

import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.ManageWebhooksUseCase;
import com.invoicing.application.port.in.ResourceNotFoundException;
import com.invoicing.application.port.out.WebhookRepository;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.message.Message;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

public class ManageWebhooksService implements ManageWebhooksUseCase {

    private static final int MAX_URL = 500;

    private final WebhookRepository webhooks;

    public ManageWebhooksService(WebhookRepository webhooks) {
        this.webhooks = webhooks;
    }

    @Override
    public Optional<Endpoint> endpoint(UUID tenantId, Environment environment) {
        return webhooks.find(tenantId, environment);
    }

    @Override
    public Endpoint save(UUID tenantId, Environment environment, String url) {
        return webhooks.save(tenantId, environment, validUrl(url));
    }

    @Override
    public Endpoint rotateSecret(UUID tenantId, Environment environment) {
        if (webhooks.find(tenantId, environment).isEmpty()) {
            throw new ResourceNotFoundException(Message.of("webhook.notFound"));
        }
        return webhooks.rotateSecret(tenantId, environment);
    }

    @Override
    public void delete(UUID tenantId, Environment environment) {
        webhooks.delete(tenantId, environment);
    }

    @Override
    public void sendTest(UUID tenantId, Environment environment) {
        if (!webhooks.enqueueTest(tenantId, environment)) {
            throw new ResourceNotFoundException(Message.of("webhook.notFound"));
        }
    }

    @Override
    public List<Delivery> deliveries(UUID tenantId, Environment environment, int limit) {
        return webhooks.deliveries(tenantId, environment, Math.clamp(limit, 1, 100));
    }

    /** Only https to a public address: the server must not be usable to reach private networks. */
    static String validUrl(String value) {
        String url = value == null ? "" : value.strip();
        if (url.isEmpty()) {
            throw new InvalidDataException("url", Message.of("field.required", "url"));
        }
        if (url.length() > MAX_URL) {
            throw new InvalidDataException("url", Message.of("field.maxLength", MAX_URL));
        }
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            throw new InvalidDataException("url", Message.of("webhook.url.invalid"));
        }
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) {
            throw new InvalidDataException("url", Message.of("webhook.url.https"));
        }
        if (!isPublicHost(uri.getHost())) {
            throw new InvalidDataException("url", Message.of("webhook.url.private"));
        }
        return url;
    }

    /** True if every address of the host is public (not loopback, private, link-local or similar). */
    public static boolean isPublicHost(String host) {
        String name = host.toLowerCase(Locale.ROOT);
        if (name.equals("localhost") || name.endsWith(".localhost") || name.endsWith(".internal")
                || name.endsWith(".local")) {
            return false;
        }
        try {
            InetAddress[] addresses = InetAddress.getAllByName(name);
            for (InetAddress address : addresses) {
                if (!isPublic(address)) {
                    return false;
                }
            }
            return addresses.length > 0;
        } catch (UnknownHostException e) {
            return false;
        }
    }

    private static boolean isPublic(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        byte[] bytes = address.getAddress();
        if (bytes.length == 4) {
            int first = bytes[0] & 0xFF;
            int second = bytes[1] & 0xFF;
            // 100.64.0.0/10 (carrier-grade NAT) and 0.0.0.0/8
            return first != 0 && !(first == 100 && second >= 64 && second <= 127);
        }
        // IPv6 unique local addresses fc00::/7
        return (bytes[0] & 0xFE) != 0xFC;
    }
}
