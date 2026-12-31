package com.example.javalab.wheel.ioc;

@MiniComponent
public class UserServiceImpl implements UserService {

    @MiniAutowired
    private OrderService orderService;

    @Override
    public String createOrder(String user) {
        return "userService → " + orderService.createOrder(user);
    }
}
