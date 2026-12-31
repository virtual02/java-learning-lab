package com.example.javalab.demo;

import com.example.javalab.wheel.ioc.CircularA;
import com.example.javalab.wheel.ioc.CircularB;
import com.example.javalab.wheel.ioc.LogAspect;
import com.example.javalab.wheel.ioc.MiniIocContainer;
import com.example.javalab.wheel.ioc.OrderServiceImpl;
import com.example.javalab.wheel.ioc.UserServiceImpl;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/demos/ioc")
public class IocDemoController {

    private static final List<Class<?>> CLASSES = Arrays.<Class<?>>asList(
            OrderServiceImpl.class,
            UserServiceImpl.class,
            LogAspect.class,
            CircularA.class,
            CircularB.class
    );

    @PostMapping("/run")
    public MiniIocContainer.Result run(@RequestBody(required = false) Map<String, Object> req) {
        boolean circular = req == null || !Boolean.FALSE.equals(req.get("circular"));
        boolean aop = req == null || !Boolean.FALSE.equals(req.get("aop"));
        MiniIocContainer container = new MiniIocContainer(CLASSES, circular, aop);
        return container.start();
    }
}
