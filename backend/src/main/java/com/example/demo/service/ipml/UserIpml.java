package com.example.demo.service.ipml;

import com.example.demo.dto.UserDto;
import java.util.List;

public interface UserIpml {

    public List<UserDto> getAllUsers();

    public UserDto getUserById(Long id);

    public UserDto getUserByUsername(String username);

    public UserDto saveUser(UserDto userDto);

    public UserDto updateUser(Long id, UserDto userDto);

    public void deleteUser(Long id);

    public boolean existsByUsername(String username);

    public UserDto convertToDto(Object user);
}
