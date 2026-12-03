package org.welhire.b2c.cv.internal.config;

import com.azure.storage.blob.BlobServiceClient;
import com.azure.storage.blob.BlobServiceClientBuilder;
import com.azure.storage.common.StorageSharedKeyCredential;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class AzureBlobConfiguration {

    @Bean
    BlobServiceClient cvBlobServiceClient(
            @Value("${app.storage.azure.account-name}")
            String accountName,
            @Value("${app.storage.azure.account-key}")
            String accountKey
    ) {
        var credential = new StorageSharedKeyCredential(
                accountName,
                accountKey
        );

        return new BlobServiceClientBuilder()
                .endpoint("https://" + accountName + ".blob.core.windows.net")
                .credential(credential)
                .buildClient();
    }
}