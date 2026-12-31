package com.example.javalab.wheel.ioc;

@MiniComponent
public class OrderServiceImpl implements OrderService {

    @Override
    public String createOrder(String user) {
        return "已为 " + user + " 创建订单（order-service）";
    }
}
