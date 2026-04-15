package com.example.jwt.security;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.example.jwt.entity.UserEntity;
import com.example.jwt.repository.UserRepository;

@Service
public class CustomUserDetailsService implements UserDetailsService {
    private final UserRepository userRepository;

    public CustomUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        UserEntity user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));

            //     EmployeeEntity employee = employeeRepository.findByUserId(user.getId())
            // .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Employee profile missing"));

            //     return new User(
            //         user.getUsername(),
            //         user.getPassword(),
            //         List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole()))
            // );
        return new CustomUserDetails(user
            // ,
            // employee.getAge(),
            // employee.getDepartmentId()
        );
    }
}
