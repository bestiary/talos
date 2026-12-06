package ua.talos.iam.internal.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import ua.talos.iam.api.ActorContext;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public final class TalosPrincipal {

    private final ActorContext actor;
    private final List<GrantedAuthority> authorities;

    public TalosPrincipal(ActorContext actor) {
        this.actor = actor;
        List<GrantedAuthority> granted = new ArrayList<>();
        granted.add(new SimpleGrantedAuthority("ROLE_" + actor.activeRole().name()));
        granted.add(new SimpleGrantedAuthority("BASE_ROLE_" + actor.baseRole().name()));
        for (String perm : actor.permissions()) {
            granted.add(new SimpleGrantedAuthority("PERM_" + perm));
        }
        this.authorities = List.copyOf(granted);
    }

    public ActorContext actor() {
        return actor;
    }

    public Collection<? extends GrantedAuthority> authorities() {
        return authorities;
    }
}
