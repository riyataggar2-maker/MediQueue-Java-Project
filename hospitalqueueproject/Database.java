package hospitalqueueproject;


import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public final class Database {
    private static final String URL = "jdbc:sqlite:hospital.db";

    private Database() {
    }

    public static void initialize() {
        String sql = """
                CREATE TABLE IF NOT EXISTS patients (
                    token TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    age INTEGER,
                    gender TEXT,
                    phone TEXT,
                    disease TEXT,
                    doctor TEXT,
                    emergency_level TEXT,
                    status TEXT NOT NULL,
                    registered_at TEXT NOT NULL
                )
                """;
        String trainingSql = """
        CREATE TABLE IF NOT EXISTS symptom_training (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            symptom_text TEXT NOT NULL,
            department TEXT NOT NULL,
            trained_at TEXT NOT NULL
        )
        """;
        String doctorSql = """
    CREATE TABLE IF NOT EXISTS doctors (
        id TEXT PRIMARY KEY,
        name TEXT NOT NULL,
        department TEXT,
        availability TEXT NOT NULL
    )
    """;

        try (Connection connection = DriverManager.getConnection(URL);
             Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
            statement.executeUpdate(trainingSql);
            statement.executeUpdate(doctorSql);
        } catch (SQLException error) {
            throw new IllegalStateException("Could not initialize hospital database.", error);
        }
    }

    public static void savePatient(HospitalQueueGUI.Patient patient) {
        String sql = """
                INSERT INTO patients
                (token, name, age, gender, phone, disease, doctor,
                 emergency_level, status, registered_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;

        try (Connection connection = DriverManager.getConnection(URL);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, patient.token);
            statement.setString(2, patient.name);
            statement.setInt(3, patient.age);
            statement.setString(4, patient.gender);
            statement.setString(5, patient.phone);
            statement.setString(6, patient.disease);
            statement.setString(7, patient.doctor);
            statement.setString(8, patient.emergencyLevel);
            statement.setString(9, patient.status);
            statement.setString(10, patient.registeredAt.toString());
            statement.executeUpdate();
        } catch (SQLException error) {
            throw new IllegalStateException("Could not save patient.", error);
        }
    }

    public static List<HospitalQueueGUI.Patient> loadPatients() {
        List<HospitalQueueGUI.Patient> patients = new ArrayList<>();
        String sql = "SELECT * FROM patients ORDER BY registered_at";

        try (Connection connection = DriverManager.getConnection(URL);
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {
            while (result.next()) {
                HospitalQueueGUI.Patient patient = new HospitalQueueGUI.Patient(
                        result.getString("token"),
                        result.getString("name"),
                        result.getInt("age"),
                        result.getString("gender"),
                        result.getString("phone"),
                        result.getString("disease"),
                        result.getString("doctor"),
                        LocalDateTime.parse(result.getString("registered_at")),
                        result.getString("emergency_level"));
                patient.status = result.getString("status");
                patients.add(patient);
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Could not load patients.", error);
        }
        return patients;
    }

    public static void updateStatus(String token, String status) {
        String sql = "UPDATE patients SET status = ? WHERE token = ?";

        try (Connection connection = DriverManager.getConnection(URL);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, status);
            statement.setString(2, token);
            statement.executeUpdate();
        } catch (SQLException error) {
            throw new IllegalStateException("Could not update patient status.", error);
        }
    }


    public static void clearPatients() {
        try (Connection connection = DriverManager.getConnection(URL);
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("DELETE FROM patients");
        } catch (SQLException error) {
            throw new IllegalStateException("Could not clear patients.", error);
        }



    }
    public static void saveTrainingExample(String symptomText, String department) {
        String sql = "INSERT INTO symptom_training (symptom_text, department, trained_at) VALUES (?, ?, ?)";

        try (Connection connection = DriverManager.getConnection(URL);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, symptomText);
            statement.setString(2, department);
            statement.setString(3, LocalDateTime.now().toString());
            statement.executeUpdate();
        } catch (SQLException error) {
            throw new IllegalStateException("Could not save training example.", error);
        }
    }

    public static List<String[]> loadTrainingExamples() {
        List<String[]> examples = new ArrayList<>();
        String sql = "SELECT symptom_text, department FROM symptom_training";

        try (Connection connection = DriverManager.getConnection(URL);
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {
            while (result.next()) {
                examples.add(new String[] {
                        result.getString("symptom_text"),
                        result.getString("department")
                });
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Could not load training examples.", error);
        }
        return examples;
    }
    public static void saveDoctor(HospitalQueueGUI.Doctor d) {
        String sql = "INSERT OR REPLACE INTO doctors (id, name, department, availability) VALUES (?, ?, ?, ?)";
        try (Connection connection = DriverManager.getConnection(URL);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, d.id);
            statement.setString(2, d.name);
            statement.setString(3, d.department);
            statement.setString(4, d.availability);
            statement.executeUpdate();
        } catch (SQLException error) {
            throw new IllegalStateException("Could not save doctor.", error);
        }
    }

    public static void deleteDoctor(String id) {
        try (Connection connection = DriverManager.getConnection(URL);
             PreparedStatement statement = connection.prepareStatement("DELETE FROM doctors WHERE id = ?")) {
            statement.setString(1, id);
            statement.executeUpdate();
        } catch (SQLException error) {
            throw new IllegalStateException("Could not delete doctor.", error);
        }
    }
    public static void updateDoctor(HospitalQueueGUI.Doctor d) {
        String sql = """
        UPDATE doctors
        SET name = ?, department = ?, availability = ?
        WHERE id = ?
        """;

        try (Connection connection = DriverManager.getConnection(URL);
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, d.name);
            statement.setString(2, d.department);
            statement.setString(3, d.availability);
            statement.setString(4, d.id);

            statement.executeUpdate();

        } catch (SQLException error) {
            throw new IllegalStateException("Could not update doctor.", error);
        }
    }
    public static List<HospitalQueueGUI.Doctor> loadDoctors() {
        List<HospitalQueueGUI.Doctor> list = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(URL);
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT * FROM doctors ORDER BY id")) {
            while (result.next()) {
                list.add(new HospitalQueueGUI.Doctor(
                        result.getString("id"),
                        result.getString("name"),
                        result.getString("department"),
                        result.getString("availability")));
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Could not load doctors.", error);
        }
        return list;
    }
    public static int countDoctors() {
        String sql = "SELECT COUNT(*) FROM doctors";
        try (Connection connection = DriverManager.getConnection(URL);
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {
            if (result.next()) return result.getInt(1);
        } catch (SQLException error) {
            throw new IllegalStateException("Could not count doctors.", error);
        }
        return 0;}
}


