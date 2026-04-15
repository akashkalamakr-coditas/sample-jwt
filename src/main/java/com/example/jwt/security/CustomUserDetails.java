package com.example.jwt.security;

import java.util.Collection;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.example.jwt.entity.UserEntity;

public class CustomUserDetails implements UserDetails {
    private final String username;
    private final String password;
    private final Integer age;
    private final Long departmentId;
    private final List<GrantedAuthority> authorities;

    public CustomUserDetails(UserEntity user //, Integer age, Long departmentId
        ) {
        this.username = user.getUsername();
        this.password = user.getPassword();
        this.age = user.getAge(); // age
        this.departmentId = user.getDepartmentId(); // departmentId
        this.authorities = List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole()));
    }

    public Integer getAge() {
        return age;
    }

    public Long getDepartmentId() {
        return departmentId;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return username;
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
