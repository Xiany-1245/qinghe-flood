package com.qinghe.server;

import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class DatabaseConnectionIT {

    @Test
    void connectsToBusinessDatabase(@Autowired SqlSessionFactory factory,
                                    @Autowired Environment environment) throws SQLException {
        try (var session = factory.openSession();
             var statement = session.getConnection().createStatement();
             var result = statement.executeQuery("SELECT DATABASE(), COUNT(*) FROM sys_user")) {
            assertTrue(result.next());
            assertEquals(environment.getProperty("QINGHE_DB_NAME", "qinghe_flood"), result.getString(1));
        }
    }
}
