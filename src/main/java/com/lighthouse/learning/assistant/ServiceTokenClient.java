package com.lighthouse.learning.assistant;

import com.lighthouse.learning.platform.http.ClientCredentialsToken;
import com.lighthouse.learning.platform.security.SecurityProperties;
import java.time.Clock;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class ServiceTokenClient extends ClientCredentialsToken {
    public ServiceTokenClient(RestClient tokenRestClient, IntegrationsProperties properties, SecurityProperties security, Clock clock) {
        super(tokenRestClient, properties.tokenEndpoint(security.issuer()), properties.clientId(), properties.clientSecret(), clock);
    }
}
