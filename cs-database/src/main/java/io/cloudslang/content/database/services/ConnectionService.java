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




package io.cloudslang.content.database.services;

import io.cloudslang.content.database.services.databases.SqlDatabase;
import io.cloudslang.content.database.services.dbconnection.DBConnectionManager;
import io.cloudslang.content.database.services.dbconnection.DBConnectionManager.DBType;
import io.cloudslang.content.database.services.dbconnection.TotalMaxPoolSizeExceedException;
import io.cloudslang.content.database.utils.Constants;
import io.cloudslang.content.database.utils.SQLInputs;
import org.jetbrains.annotations.NotNull;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import static io.cloudslang.content.database.utils.SQLInputsUtils.getDbClassForType;
import static io.cloudslang.content.database.utils.SQLInputsUtils.getDbEnumForType;
import static org.apache.commons.lang3.StringUtils.join;

/**
 * Created by victor on 13.01.2017.
 */
public class ConnectionService {

    private static final int MSSQL_LOGIN_FAILED_ERROR_CODE = 18456;
    private static final int ORACLE_INVALID_CREDENTIALS_ERROR_CODE = 1017;
    private static final int MYSQL_ACCESS_DENIED_ERROR_CODE = 1045;

    private DBConnectionManager dbConnectionManager = null;

    public Connection setUpConnection(@NotNull final SQLInputs sqlInputs) throws SQLException {
        dbConnectionManager = DBConnectionManager.getInstance();
        final List<String> connectionUrls = getConnectionUrls(sqlInputs);
        return obtainConnection(connectionUrls, sqlInputs);
    }

    public List<String> getConnectionUrls(@NotNull final SQLInputs sqlInputs) {
        final SqlDatabase currentDatabase = getDbClassForType(sqlInputs.getDbType());
        return currentDatabase.setUp(sqlInputs);
    }

    private Connection obtainConnection(@NotNull final List<String> dbUrls, @NotNull final SQLInputs sqlInputs) {
        final DBType enumDbType = getDbEnumForType(sqlInputs.getDbType());
        final Properties properties = sqlInputs.getDatabasePoolingProperties();
        final List<String> exceptionsList = new ArrayList<>();

        for (final String currentUrl : dbUrls) {
            try {
                final Connection dbCon = dbConnectionManager.getConnection(enumDbType, sqlInputs.getAuthenticationType(), currentUrl, sqlInputs.getUsername(), sqlInputs.getPassword(), properties);
                sqlInputs.setDbUrl(currentUrl);
                return dbCon;
            } catch (TotalMaxPoolSizeExceedException e) {
                throw new RuntimeException(e.getMessage(), e.getCause());
            } catch (SQLException e) {
                // The server was reached but rejected the credentials, so the url is valid: report the login error as is.
                if (isAuthenticationFailure(e, enumDbType)) {
                    throw new RuntimeException(e.getMessage());
                }
                exceptionsList.add(e.getMessage());
            }
        }

        throw new RuntimeException("Couldn't find a valid url to connect to." + Constants.NEW_LINE +
                join(exceptionsList, Constants.NEW_LINE));
    }

    boolean isAuthenticationFailure(final SQLException exception, final DBType dbType) {
        for (Throwable current = exception; current != null; current = current.getCause()) {
            if (current instanceof SQLException) {
                final SQLException sqlException = (SQLException) current;
                final String sqlState = sqlException.getSQLState();
                // SQLState class 28 = invalid authorization specification (ANSI/ISO standard).
                if (sqlState != null && sqlState.startsWith("28")) {
                    return true;
                }
                final int errorCode = sqlException.getErrorCode();
                if ((dbType == DBType.MSSQL && errorCode == MSSQL_LOGIN_FAILED_ERROR_CODE)
                        || (dbType == DBType.ORACLE && errorCode == ORACLE_INVALID_CREDENTIALS_ERROR_CODE)
                        || (dbType == DBType.MYSQL && errorCode == MYSQL_ACCESS_DENIED_ERROR_CODE)) {
                    return true;
                }
            }
            if (current.getCause() == current) {
                break;
            }
        }
        return false;
    }
}
