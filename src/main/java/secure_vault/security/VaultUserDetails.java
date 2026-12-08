package secure_vault.security;

import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import secure_vault.entity.Role;
import secure_vault.entity.User;

import java.util.Collection;
import java.util.List;

@Getter
public class VaultUserDetails implements UserDetails {

    private final Long id;
    private final String email;
    private final String password;
    private final Role role;
    private final boolean emailVerified;
    private final boolean twoFactorEnabled;
    private final Collection<? extends GrantedAuthority> authorities;

    public VaultUserDetails(User user) {
        this.id = user.getId();
        this.email = user.getEmail();
        this.password = user.getPasswordHash() != null ? user.getPasswordHash() : "";
        this.role = user.getRole();
        this.emailVerified = user.isEmailVerified();
        this.twoFactorEnabled = user.isTwoFactorEnabled();
        this.authorities = List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()));
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}
