package com.mori.realtime;

import com.mori.order.Order;
import com.mori.order.OrderRepository;
import com.mori.outlet.OutletAccessService;
import com.mori.security.AuthUser;
import com.mori.security.JwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

/**
 * Authenticates the STOMP CONNECT frame with the same JWT used for REST and authorizes every SUBSCRIBE:
 * customers may follow only their own orders; staff only the outlets they operate.
 */
@Component
public class StompAuthInterceptor implements ChannelInterceptor {

    private static final Pattern ORDER_TOPIC = Pattern.compile("^/topic/orders/([0-9a-fA-F-]{36})$");
    private static final Pattern OUTLET_TOPIC = Pattern.compile("^/topic/outlets/([0-9a-fA-F-]{36})/orders$");

    private final JwtService jwtService;
    private final OrderRepository orders;
    private final OutletAccessService access;

    public StompAuthInterceptor(JwtService jwtService, OrderRepository orders, OutletAccessService access) {
        this.jwtService = jwtService;
        this.orders = orders;
        this.access = access;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }
        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            accessor.setUser(authenticate(accessor.getFirstNativeHeader("Authorization")));
        } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            authorizeSubscription(accessor.getUser(), accessor.getDestination());
        }
        return message;
    }

    private Authentication authenticate(String header) {
        if (header == null || !header.startsWith("Bearer ")) {
            throw new MessageDeliveryException("Missing Authorization header");
        }
        try {
            Claims claims = jwtService.parse(header.substring(7));
            String role = claims.get("role", String.class);
            return new UsernamePasswordAuthenticationToken(new AuthUser(UUID.fromString(claims.getSubject()), role),
                    null, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
        } catch (JwtException | IllegalArgumentException e) {
            throw new MessageDeliveryException("Invalid access token");
        }
    }

    private void authorizeSubscription(java.security.Principal principal, String destination) {
        if (!(principal instanceof Authentication authentication)
                || !(authentication.getPrincipal() instanceof AuthUser user) || destination == null) {
            throw new MessageDeliveryException("Not authenticated");
        }
        Matcher orderMatch = ORDER_TOPIC.matcher(destination);
        if (orderMatch.matches()) {
            Order order = orders.findById(parse(orderMatch.group(1)))
                    .orElseThrow(() -> new MessageDeliveryException("Access denied"));
            if (order.getUserId().equals(user.id()) || access.canOperate(user, order.getOutletId())) {
                return;
            }
            throw new MessageDeliveryException("Access denied");
        }
        Matcher outletMatch = OUTLET_TOPIC.matcher(destination);
        if (outletMatch.matches() && access.canOperate(user, parse(outletMatch.group(1)))) {
            return;
        }
        throw new MessageDeliveryException("Access denied");
    }

    private static UUID parse(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new MessageDeliveryException("Access denied");
        }
    }
}
