package com.skillcraft;

import com.skillcraft.config.SqlServerDatabaseInitializer;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class SkillCraftApplication {

    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(SkillCraftApplication.class);
        app.addListeners(new SqlServerDatabaseInitializer());
        app.run(args);
    }
}
