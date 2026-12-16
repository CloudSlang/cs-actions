/*
 * Copyright 2026-2027 Open Text
 * This program and the accompanying materials
 * are made available under the terms of the Apache License v2.0 which accompany this distribution.
 *
 * The Apache License is available at
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.cloudslang.content.office365.services;

import com.microsoft.graph.models.UploadSession;
import io.cloudslang.content.office365.entities.Office365CommonInputs;
import okhttp3.OkHttpClient;
import org.apache.hc.client5.http.ssl.NoopHostnameVerifier;
import org.junit.jupiter.api.Test;

import javax.net.ssl.X509TrustManager;
import java.security.cert.X509Certificate;
import java.util.Map;

import static io.cloudslang.content.constants.OutputNames.RETURN_RESULT;
import static io.cloudslang.content.httpclient.utils.Outputs.HTTPClientOutputs.STATUS_CODE;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UploadBigFileImplTest {

    @Test
    void getUploadSessionPopulatesGraphSdkSession() {
        Map<String, String> result = Map.of(
                STATUS_CODE, "200",
                RETURN_RESULT, """
                        {
                          "uploadUrl": "https://example.test/upload",
                          "expirationDateTime": "2026-10-21T10:30:00Z",
                          "nextExpectedRanges": ["0-"]
                        }
                        """);

        UploadSession uploadSession = UploadBigFileImpl.getUploadSession(result);

        assertEquals("https://example.test/upload", uploadSession.getUploadUrl());
        assertEquals("0-", uploadSession.getNextExpectedRanges().get(0));
        assertNotNull(uploadSession.getExpirationDateTime());
    }

    @Test
    void strictTlsConfigurationValidatesCertificateChainAndHostname() throws Exception {
        Office365CommonInputs commonInputs = Office365CommonInputs.builder()
                .trustAllRoots("false")
                .x509HostnameVerifier("strict")
                .build();

        X509TrustManager trustManager = UploadBigFileImpl.createTrustManager(commonInputs);
        assertThrows(IllegalArgumentException.class,
                () -> trustManager.checkServerTrusted(new X509Certificate[0], "RSA"));

        OkHttpClient client = UploadBigFileImpl.createHttpClientBuilder(commonInputs).build();
        assertFalse(client.hostnameVerifier() instanceof NoopHostnameVerifier);
    }

    @Test
    void tlsVerificationCanOnlyBeDisabledByExplicitCommonInputs() throws Exception {
        Office365CommonInputs commonInputs = Office365CommonInputs.builder()
                .trustAllRoots("true")
                .x509HostnameVerifier("allow_all")
                .build();

        X509TrustManager trustManager = UploadBigFileImpl.createTrustManager(commonInputs);
        assertDoesNotThrow(() -> trustManager.checkServerTrusted(new X509Certificate[0], "RSA"));

        OkHttpClient client = UploadBigFileImpl.createHttpClientBuilder(commonInputs).build();
        assertTrue(client.hostnameVerifier() instanceof NoopHostnameVerifier);
    }
}
