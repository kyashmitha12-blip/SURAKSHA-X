package com.surakshax.dashboard;

import com.surakshax.dashboard.client.BackendApiClient;
import com.surakshax.dashboard.model.DashboardModels.*;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class SurakshaDashboardApp extends Application {

    private static final DateTimeFormatter CLOCK_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter SHORT_TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final BackendApiClient apiClient = new BackendApiClient(
            System.getenv().getOrDefault("SURAKSHA_BACKEND_URL", "http://localhost:8080"));

    // Header
    private Label esp32HeaderPill;
    private Label modeHeaderPill;
    private Label liveIndicatorLabel;
    private Label clockLabel;
    private HBox simBannerBox;
    private Label simBannerLabel;
    private ComboBox<String> scenarioCombo;
    private ComboBox<String> operatingModeCombo;

    // Hardware Connection Panel
    private ComboBox<String> comPortCombo;
    private ComboBox<Integer> baudRateCombo;
    private Label serialStatePill;
    private Label serialDhtStatusPill;
    private Label serialMpuStatusPill;
    private Label serialOledStatusPill;
    private Label serialLastMsgLabel;
    private Label serialDetailLabel;
    private Label buzzerCmdLabel;

    // Overall Status Panel
    private VBox overallStatusPanel;
    private Label overallStatusTitle;
    private Label overallActionLabel;
    private Label envRiskBadge;
    private Label moveRiskBadge;
    private Label engineBadge;
    private Label assessmentTimeLabel;

    // Environmental Cards
    private Label tempValueLabel;
    private Label heatIndexNoteLabel;
    private Label humidityValueLabel;
    private Label envRiskCardValue;
    private Label envThresholdSummary;

    // Movement Cards
    private Label accelMagLabel;
    private Label accelAxesLabel;
    private Label gyroMagLabel;
    private Label gyroAxesLabel;
    private Label moveStateLabel;

    // Fall Detection Panel
    private Label fallStateBadge;
    private Label fallDetailLabel;
    private Label fallTimestampLabel;

    // Charts
    private XYChart.Series<String, Number> tempSeries;
    private XYChart.Series<String, Number> humiditySeries;
    private XYChart.Series<String, Number> accelSeries;
    private XYChart.Series<String, Number> gyroSeries;
    private XYChart.Series<String, Number> riskSeries;

    // Alerts Table
    private TableView<AlertRecord> alertTable;

    // System Info
    private Label sysEsp32Label;
    private Label sysDht22Label;
    private Label sysMpuLabel;
    private Label sysOledBuzzerLabel;
    private Label sysBackendDbLabel;
    private Label sysCountsLabel;
    private Label sysLastUpdateLabel;
    private Label sysSmsLabel;
    private Label sysEdgeAiLabel;

    private volatile boolean pollingInFlight = false;

    @Override
    public void start(Stage stage) {
        BorderPane root = new BorderPane();
        root.getStyleClass().add("root");

        VBox topContainer = new VBox(8);
        topContainer.getChildren().addAll(buildHeader(), buildSimulationBanner());
        root.setTop(topContainer);

        VBox mainContent = new VBox(16);
        mainContent.setPadding(new Insets(16, 20, 24, 20));
        mainContent.getChildren().addAll(
                buildHardwareConnectionPanel(),
                buildOverallStatusPanel(),
                buildEnvironmentalRow(),
                buildMovementAndFallRow(),
                buildChartsGrid(),
                buildBottomRow()
        );

        ScrollPane scrollPane = new ScrollPane(mainContent);
        scrollPane.setFitToWidth(true);
        root.setCenter(scrollPane);

        Scene scene = new Scene(root, 1440, 920);
        var cssUrl = getClass().getResource("/styles/suraksha-dark.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        }

        stage.setTitle("SURAKSHA-X | Intelligent Wearable Safety Monitoring System");
        stage.setScene(scene);
        stage.show();

        startClockAndPolling();
    }

    private HBox buildHeader() {
        HBox header = new HBox(16);
        header.getStyleClass().add("header-bar");
        header.setAlignment(Pos.CENTER_LEFT);

        VBox brandBox = new VBox(2);
        Label title = new Label("SURAKSHA-X");
        title.getStyleClass().add("brand-title");
        Label subtitle = new Label("Intelligent Wearable Safety Monitoring & Risk Assessment");
        subtitle.getStyleClass().add("brand-subtitle");
        brandBox.getChildren().addAll(title, subtitle);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        esp32HeaderPill = createPill("ESP32: CHECKING", "pill-gray");
        modeHeaderPill = createPill("MODE: HARDWARE", "pill-blue");
        liveIndicatorLabel = createPill("LIVE", "pill-green");
        clockLabel = new Label(LocalDateTime.now().format(CLOCK_FMT));
        clockLabel.setStyle("-fx-text-fill: #94A3B8; -fx-font-size: 12px;");

        scenarioCombo = new ComboBox<>(FXCollections.observableArrayList(
                "NORMAL", "HEAT_WARNING", "HIGH_HEAT_RISK",
                "POTENTIAL_FALL", "CONFIRMED_FALL", "UNUSUAL_INACTIVITY",
                "SENSOR_DISCONNECTED", "MISSING_INVALID_DATA"
        ));
        scenarioCombo.setValue("NORMAL");

        Button runSimBtn = new Button("Run Simulation");
        runSimBtn.getStyleClass().add("btn-primary");
        runSimBtn.setOnAction(e -> runAsync(() -> apiClient.triggerSimulationScenario(scenarioCombo.getValue())));

        operatingModeCombo = new ComboBox<>(FXCollections.observableArrayList(
                "HARDWARE_USB", "SIMULATION", "HARDWARE_WIFI"
        ));
        operatingModeCombo.setValue("HARDWARE_USB");
        operatingModeCombo.setOnAction(e -> {
            String m = operatingModeCombo.getValue();
            if (m != null) {
                runAsync(() -> apiClient.setOperatingMode(m));
            }
        });

        Button thresholdBtn = new Button("Thresholds");
        thresholdBtn.setOnAction(e -> openThresholdDialog());

        header.getChildren().addAll(
                brandBox, spacer,
                esp32HeaderPill, modeHeaderPill, liveIndicatorLabel, clockLabel,
                operatingModeCombo, scenarioCombo, runSimBtn, thresholdBtn
        );
        return header;
    }

    private HBox buildSimulationBanner() {
        simBannerBox = new HBox(12);
        simBannerBox.getStyleClass().add("sim-banner");
        simBannerBox.setAlignment(Pos.CENTER_LEFT);
        simBannerBox.setVisible(false);
        simBannerBox.setManaged(false);
        VBox.setMargin(simBannerBox, new Insets(0, 20, 0, 20));

        simBannerLabel = new Label("SIMULATION MODE - NOT REAL HARDWARE DATA");
        simBannerLabel.getStyleClass().add("sim-banner-text");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button stopSimBtn = new Button("Stop Simulation");
        stopSimBtn.getStyleClass().add("btn-danger");
        stopSimBtn.setOnAction(e -> runAsync(() -> apiClient.setOperatingMode("HARDWARE_USB")));

        simBannerBox.getChildren().addAll(simBannerLabel, spacer, stopSimBtn);
        return simBannerBox;
    }

    private VBox buildHardwareConnectionPanel() {
        VBox panel = createCard("ESP32 USB SERIAL CONNECTION PANEL (OFFLINE LOCAL MODE)");

        HBox controlsRow = new HBox(10);
        controlsRow.setAlignment(Pos.CENTER_LEFT);

        serialStatePill = createPill("DEVICE DISCONNECTED", "pill-gray");
        serialDhtStatusPill = createPill("DHT22: UNKNOWN", "pill-gray");
        serialMpuStatusPill = createPill("MPU6050: UNKNOWN", "pill-gray");
        serialOledStatusPill = createPill("OLED: UNKNOWN", "pill-gray");

        comPortCombo = new ComboBox<>();
        comPortCombo.setPromptText("Auto / Select COM Port");
        comPortCombo.setPrefWidth(160);

        Button refreshPortsBtn = new Button("Refresh Ports");
        refreshPortsBtn.setOnAction(e -> refreshComPorts());

        baudRateCombo = new ComboBox<>(FXCollections.observableArrayList(9600, 57600, 115200, 230400));
        baudRateCombo.setValue(115200);

        Button connectBtn = new Button("Connect");
        connectBtn.getStyleClass().add("btn-primary");
        connectBtn.setOnAction(e -> runAsync(() -> apiClient.connectSerial(
                comPortCombo.getValue(), baudRateCombo.getValue() != null ? baudRateCombo.getValue() : 115200)));

        Button disconnectBtn = new Button("Disconnect");
        disconnectBtn.setOnAction(e -> runAsync(apiClient::disconnectSerial));

        Button reconnectBtn = new Button("Reconnect");
        reconnectBtn.setOnAction(e -> runAsync(apiClient::reconnectSerial));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        controlsRow.getChildren().addAll(
                serialStatePill, serialDhtStatusPill, serialMpuStatusPill, serialOledStatusPill,
                spacer,
                new Label("Port:"), comPortCombo, refreshPortsBtn,
                new Label("Baud:"), baudRateCombo,
                connectBtn, disconnectBtn, reconnectBtn
        );

        serialDetailLabel = new Label("Serial Port: -- | Baud: 115200 | Last Message Time: --");
        serialDetailLabel.getStyleClass().add("metric-sub");

        serialLastMsgLabel = new Label("Last Serial JSON: (awaiting data)");
        serialLastMsgLabel.getStyleClass().add("metric-sub");
        serialLastMsgLabel.setWrapText(true);

        Button muteBtn = new Button("Mute Buzzer");
        muteBtn.getStyleClass().add("btn-danger");
        muteBtn.setOnAction(e -> sendBuzzerCommand("MUTE"));

        Button unmuteBtn = new Button("Unmute Buzzer");
        unmuteBtn.getStyleClass().add("btn-primary");
        unmuteBtn.setOnAction(e -> sendBuzzerCommand("UNMUTE"));

        buzzerCmdLabel = new Label("Buzzer command: --");
        buzzerCmdLabel.getStyleClass().add("metric-sub");
        buzzerCmdLabel.setWrapText(true);

        HBox buzzerRow = new HBox(10,
                new Label("Buzzer control (sensing stays active):"),
                muteBtn, unmuteBtn, buzzerCmdLabel);
        buzzerRow.setAlignment(Pos.CENTER_LEFT);

        panel.getChildren().addAll(controlsRow, serialDetailLabel, serialLastMsgLabel, buzzerRow);
        refreshComPorts();
        return panel;
    }

    private void refreshComPorts() {
        CompletableFuture.runAsync(() -> {
            try {
                List<SerialPortInfo> ports = apiClient.fetchSerialPorts();
                List<String> names = ports.stream().map(p -> p.systemPortName).toList();
                Platform.runLater(() -> {
                    String current = comPortCombo.getValue();
                    comPortCombo.setItems(FXCollections.observableArrayList(names));
                    if (current != null && names.contains(current)) {
                        comPortCombo.setValue(current);
                    } else if (!names.isEmpty()) {
                        comPortCombo.setValue(names.get(0));
                    }
                });
            } catch (Exception ignored) {
            }
        });
    }

    private VBox buildOverallStatusPanel() {
        overallStatusPanel = new VBox(8);
        overallStatusPanel.getStyleClass().add("status-panel-error");

        HBox topRow = new HBox(12);
        topRow.setAlignment(Pos.CENTER_LEFT);
        overallStatusTitle = new Label("SENSOR ERROR - MONITORING UNAVAILABLE");
        overallStatusTitle.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #F8FAFC;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        envRiskBadge = createPill("ENV: UNAVAILABLE", "pill-gray");
        moveRiskBadge = createPill("MOVE: UNAVAILABLE", "pill-gray");
        engineBadge = createPill("ENGINE: RULE_BASED (Edge AI Ready)", "pill-blue");

        topRow.getChildren().addAll(overallStatusTitle, spacer, envRiskBadge, moveRiskBadge, engineBadge);

        overallActionLabel = new Label("Awaiting backend telemetry...");
        overallActionLabel.setStyle("-fx-font-size: 13px; -fx-text-fill: #CBD5E1;");

        assessmentTimeLabel = new Label("Last assessment: --");
        assessmentTimeLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #94A3B8;");

        overallStatusPanel.getChildren().addAll(topRow, overallActionLabel, assessmentTimeLabel);
        return overallStatusPanel;
    }

    private HBox buildEnvironmentalRow() {
        HBox row = new HBox(16);

        VBox tempCard = createCard("AMBIENT AIR TEMPERATURE (DHT22)");
        tempValueLabel = new Label("-- °C");
        tempValueLabel.getStyleClass().add("metric-value");
        heatIndexNoteLabel = new Label("Surrounding air, not body temperature.");
        heatIndexNoteLabel.getStyleClass().add("metric-sub");
        tempCard.getChildren().addAll(tempValueLabel, heatIndexNoteLabel);

        VBox humCard = createCard("RELATIVE HUMIDITY (DHT22)");
        humidityValueLabel = new Label("-- %");
        humidityValueLabel.getStyleClass().add("metric-value");
        Label humSub = new Label("Ambient air humidity - not a medical measurement");
        humSub.getStyleClass().add("metric-sub");
        humCard.getChildren().addAll(humidityValueLabel, humSub);

        VBox envRiskCard = createCard("ENVIRONMENTAL RISK");
        envRiskCardValue = new Label("UNAVAILABLE");
        envRiskCardValue.getStyleClass().add("metric-value");
        envThresholdSummary = new Label("Prototype thresholds (not certified safety limits): "
                + "temp warn >= 35°C / clear <= 34°C; RH warn >= 80% / clear <= 77%; "
                + "2 valid readings to warn, 3 to clear.");
        envThresholdSummary.getStyleClass().add("metric-sub");
        envThresholdSummary.setWrapText(true);
        envRiskCard.getChildren().addAll(envRiskCardValue, envThresholdSummary);

        HBox.setHgrow(tempCard, Priority.ALWAYS);
        HBox.setHgrow(humCard, Priority.ALWAYS);
        HBox.setHgrow(envRiskCard, Priority.ALWAYS);
        row.getChildren().addAll(tempCard, humCard, envRiskCard);
        return row;
    }

    private HBox buildMovementAndFallRow() {
        HBox row = new HBox(16);

        VBox accelCard = createCard("ACCELERATION (MPU-6050 / MPU-6500)");
        accelMagLabel = new Label("-- m/s²");
        accelMagLabel.getStyleClass().add("metric-value");
        accelAxesLabel = new Label("X: -- | Y: -- | Z: --");
        accelAxesLabel.getStyleClass().add("metric-sub");
        accelCard.getChildren().addAll(accelMagLabel, accelAxesLabel);

        VBox gyroCard = createCard("GYROSCOPE");
        gyroMagLabel = new Label("-- rad/s");
        gyroMagLabel.getStyleClass().add("metric-value");
        gyroAxesLabel = new Label("X: -- | Y: -- | Z: --");
        gyroAxesLabel.getStyleClass().add("metric-sub");
        gyroCard.getChildren().addAll(gyroMagLabel, gyroAxesLabel);

        VBox moveCard = createCard("MOVEMENT & FALL DETECTION");
        moveStateLabel = new Label("SENSOR_UNAVAILABLE");
        moveStateLabel.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: #F8FAFC;");
        fallStateBadge = createPill("NO DATA", "pill-gray");
        fallDetailLabel = new Label("Firmware multi-stage: impact >= 2.5g -> posture change -> post-impact stillness");
        fallDetailLabel.getStyleClass().add("metric-sub");
        fallDetailLabel.setWrapText(true);
        fallTimestampLabel = new Label("Detection timestamp: --");
        fallTimestampLabel.getStyleClass().add("metric-sub");
        moveCard.getChildren().addAll(moveStateLabel, fallStateBadge, fallDetailLabel, fallTimestampLabel);

        HBox.setHgrow(accelCard, Priority.ALWAYS);
        HBox.setHgrow(gyroCard, Priority.ALWAYS);
        HBox.setHgrow(moveCard, Priority.ALWAYS);
        row.getChildren().addAll(accelCard, gyroCard, moveCard);
        return row;
    }

    private GridPane buildChartsGrid() {
        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(16);

        tempSeries = new XYChart.Series<>();
        tempSeries.setName("Temp (°C)");
        humiditySeries = new XYChart.Series<>();
        humiditySeries.setName("Humidity (%)");
        accelSeries = new XYChart.Series<>();
        accelSeries.setName("|Accel| (m/s²)");
        gyroSeries = new XYChart.Series<>();
        gyroSeries.setName("|Gyro| (rad/s)");
        riskSeries = new XYChart.Series<>();
        riskSeries.setName("Risk Level (0=Norm, 1=Warn, 2=Crit)");

        grid.add(wrapChart("Temperature History (°C)", "Time", "°C", tempSeries), 0, 0);
        grid.add(wrapChart("Humidity History (%)", "Time", "%", humiditySeries), 1, 0);
        grid.add(wrapChart("Acceleration Magnitude (m/s²)", "Time", "m/s²", accelSeries), 0, 1);
        grid.add(wrapChart("Gyroscope Activity (rad/s)", "Time", "rad/s", gyroSeries), 1, 1);
        VBox riskChartBox = wrapChart("Overall Safety Risk History", "Time", "Level", riskSeries);
        GridPane.setColumnSpan(riskChartBox, 2);
        grid.add(riskChartBox, 0, 2);

        ColumnConstraints col = new ColumnConstraints();
        col.setPercentWidth(50);
        grid.getColumnConstraints().addAll(col, col);
        return grid;
    }

    private VBox wrapChart(String title, String xLabel, String yLabel, XYChart.Series<String, Number> series) {
        VBox card = createCard(title);
        CategoryAxis xAxis = new CategoryAxis();
        xAxis.setLabel(xLabel);
        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel(yLabel);
        LineChart<String, Number> chart = new LineChart<>(xAxis, yAxis);
        chart.setAnimated(false);
        chart.setCreateSymbols(false);
        chart.setPrefHeight(210);
        chart.getData().add(series);
        card.getChildren().add(chart);
        return card;
    }

    private HBox buildBottomRow() {
        HBox row = new HBox(16);

        VBox alertCard = createCard("ALERT HISTORY");
        alertTable = buildAlertTable();
        alertCard.getChildren().add(alertTable);
        HBox.setHgrow(alertCard, Priority.ALWAYS);

        VBox sysCard = createCard("SYSTEM & HARDWARE DIAGNOSTICS");
        sysCard.setPrefWidth(400);
        sysEsp32Label = new Label("ESP32: --");
        sysDht22Label = new Label("DHT22: --");
        sysMpuLabel = new Label("MPU Sensor: --");
        sysOledBuzzerLabel = new Label("OLED / Buzzer: --");
        sysBackendDbLabel = new Label("Backend / MySQL: Checking...");
        sysCountsLabel = new Label("Readings: 0 | Alerts: 0");
        sysLastUpdateLabel = new Label("Last Update: --");
        sysSmsLabel = new Label("SMS / Notify: --");
        sysSmsLabel.setWrapText(true);
        sysSmsLabel.getStyleClass().add("metric-sub");
        sysEdgeAiLabel = new Label("Edge AI: Rule-based (Model not loaded)");
        sysEdgeAiLabel.setWrapText(true);
        sysEdgeAiLabel.getStyleClass().add("metric-sub");
        sysCard.getChildren().addAll(
                sysEsp32Label, sysDht22Label, sysMpuLabel,
                sysOledBuzzerLabel, sysBackendDbLabel, sysCountsLabel,
                sysLastUpdateLabel, sysSmsLabel, sysEdgeAiLabel
        );

        row.getChildren().addAll(alertCard, sysCard);
        return row;
    }

    @SuppressWarnings("unchecked")
    private TableView<AlertRecord> buildAlertTable() {
        TableView<AlertRecord> table = new TableView<>();
        table.setPrefHeight(260);

        TableColumn<AlertRecord, String> idCol = new TableColumn<>("ID");
        idCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().id)));
        idCol.setPrefWidth(45);

        TableColumn<AlertRecord, String> catCol = new TableColumn<>("Category");
        catCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().alertCategory));
        catCol.setPrefWidth(135);

        TableColumn<AlertRecord, String> riskCol = new TableColumn<>("Risk");
        riskCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().riskLevel));
        riskCol.setPrefWidth(80);

        TableColumn<AlertRecord, String> descCol = new TableColumn<>("Description");
        descCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().eventDescription));
        descCol.setPrefWidth(260);

        TableColumn<AlertRecord, String> envCol = new TableColumn<>("T / RH / |a|");
        envCol.setCellValueFactory(c -> {
            AlertRecord a = c.getValue();
            String s = String.format("%s°C / %s%% / %s",
                    a.temperatureAtDetection != null ? String.format("%.1f", a.temperatureAtDetection) : "--",
                    a.humidityAtDetection != null ? String.format("%.0f", a.humidityAtDetection) : "--",
                    a.accelerationMagnitude != null ? String.format("%.1f", a.accelerationMagnitude) : "--");
            return new SimpleStringProperty(s);
        });
        envCol.setPrefWidth(130);

        TableColumn<AlertRecord, String> timeCol = new TableColumn<>("Time");
        timeCol.setCellValueFactory(c -> new SimpleStringProperty(formatInstant(c.getValue().createdAt)));
        timeCol.setPrefWidth(85);

        TableColumn<AlertRecord, String> notifCol = new TableColumn<>("Notify");
        notifCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().notificationStatus));
        notifCol.setPrefWidth(110);

        TableColumn<AlertRecord, String> ackCol = new TableColumn<>("Action");
        ackCol.setCellFactory(col -> new TableCell<>() {
            private final Button btn = new Button("Ack");
            {
                btn.setOnAction(e -> {
                    AlertRecord rec = getTableView().getItems().get(getIndex());
                    runAsync(() -> apiClient.acknowledgeAlert(rec.id, "DashboardOperator"));
                });
            }
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setGraphic(null);
                } else {
                    AlertRecord rec = getTableView().getItems().get(getIndex());
                    if (rec.acknowledged) {
                        setGraphic(new Label("ACK (" + rec.acknowledgedBy + ")"));
                    } else {
                        setGraphic(btn);
                    }
                }
            }
        });
        ackCol.setPrefWidth(110);

        table.getColumns().addAll(idCol, catCol, riskCol, descCol, envCol, timeCol, notifCol, ackCol);
        return table;
    }

    private void startClockAndPolling() {
        Timeline timeline = new Timeline(new KeyFrame(Duration.seconds(1.5), e -> {
            clockLabel.setText(LocalDateTime.now().format(CLOCK_FMT));
            refreshAllData();
        }));
        timeline.setCycleCount(Timeline.INDEFINITE);
        timeline.play();
        refreshAllData();
    }

    private void refreshAllData() {
        if (pollingInFlight) return;
        pollingInFlight = true;

        CompletableFuture.runAsync(() -> {
            try {
                Snapshot snapshot = apiClient.fetchSnapshot();
                List<SensorReading> history = apiClient.fetchHistory(40);
                List<RiskAssessment> riskHistory = apiClient.fetchRiskHistory(40);
                List<AlertRecord> alerts = apiClient.fetchAlerts(30);

                NotificationStatus notification = null;
                try { notification = apiClient.fetchLatestNotification(); } catch (Exception ignored) { }
                BuzzerCommand buzzerCommand = null;
                try { buzzerCommand = apiClient.fetchBuzzerStatus(); } catch (Exception ignored) { }

                NotificationStatus latestNotification = notification;
                BuzzerCommand latestBuzzerCommand = buzzerCommand;
                Platform.runLater(() -> applyUiUpdate(snapshot, history, riskHistory, alerts,
                        latestNotification, latestBuzzerCommand));
            } catch (Exception ex) {
                Platform.runLater(() -> applyOfflineState(ex.getMessage()));
            } finally {
                pollingInFlight = false;
            }
        });
    }

    private void applyUiUpdate(
            Snapshot s,
            List<SensorReading> history,
            List<RiskAssessment> riskHistory,
            List<AlertRecord> alerts,
            NotificationStatus notification,
            BuzzerCommand buzzerCommand) {

        boolean isSim = "SIMULATION".equalsIgnoreCase(s.operatingMode);
        simBannerBox.setVisible(isSim);
        simBannerBox.setManaged(isSim);
        if (isSim) {
            simBannerLabel.setText(s.modeBanner != null ? s.modeBanner : "SIMULATION MODE - NOT REAL HARDWARE DATA");
            setPill(modeHeaderPill, "MODE: SIMULATION", "pill-amber");
        } else if ("HARDWARE_WIFI".equalsIgnoreCase(s.operatingMode)) {
            setPill(modeHeaderPill, "MODE: HARDWARE WIFI", "pill-blue");
        } else {
            setPill(modeHeaderPill, "MODE: HARDWARE USB", "pill-blue");
        }

        if (operatingModeCombo != null && s.operatingMode != null
                && !s.operatingMode.equals(operatingModeCombo.getValue())) {
            operatingModeCombo.setValue(s.operatingMode);
        }

        if (s.serialStatus != null) {
            String st = s.serialStatus.state != null ? s.serialStatus.state : "DISCONNECTED";
            String pillCls = switch (st) {
                case "CONNECTED" -> "pill-green";
                case "CONNECTING" -> "pill-amber";
                case "CONNECTION_ERROR" -> "pill-red";
                default -> "pill-gray";
            };
            setPill(serialStatePill, s.serialStatus.stateLabel != null ? s.serialStatus.stateLabel : st, pillCls);

            String portStr = (s.serialStatus.portName != null && !s.serialStatus.portName.isBlank())
                    ? s.serialStatus.portName : "None";
            String errPart = (s.serialStatus.lastError != null && !s.serialStatus.lastError.isBlank())
                    ? " | Error: " + s.serialStatus.lastError : "";
            serialDetailLabel.setText("Serial Port: " + portStr
                    + " | Baud: " + s.serialStatus.baudRate
                    + " | Last Message Time: " + formatInstant(s.serialStatus.lastMessageAt)
                    + errPart);

            String rawMsg = (s.serialStatus.lastMessage != null && !s.serialStatus.lastMessage.isBlank())
                    ? s.serialStatus.lastMessage : "(no serial JSON received yet)";
            if (rawMsg.length() > 160) {
                rawMsg = rawMsg.substring(0, 160) + "...";
            }
            serialLastMsgLabel.setText("Last Serial JSON: " + rawMsg);
        }

        if (s.device != null) {
            boolean conn = s.device.connectionStatus != null && s.device.connectionStatus.startsWith("CONNECTED");
            setPill(esp32HeaderPill, conn ? "DEVICE CONNECTED" : "DEVICE DISCONNECTED", conn ? "pill-green" : "pill-red");
            setPill(serialDhtStatusPill, "DHT22: " + s.device.dht22Status,
                    "OK".equals(s.device.dht22Status) ? "pill-green" : "pill-red");
            setPill(serialMpuStatusPill, "MPU6050: " + s.device.mpuStatus,
                    "OK".equals(s.device.mpuStatus) ? "pill-green" : "pill-red");
            setPill(serialOledStatusPill, "OLED: " + s.device.oledStatus,
                    "OK".equals(s.device.oledStatus) ? "pill-green" : "pill-gray");
        }
        setPill(liveIndicatorLabel, "LIVE", "pill-green");

        // Overall status
        if (s.latestRisk != null) {
            overallStatusTitle.setText(s.latestRisk.overallStatusLabel);
            overallActionLabel.setText(s.latestRisk.recommendedAction);
            assessmentTimeLabel.setText("Last assessment: " + formatInstant(s.latestRisk.assessedAt));
            applyStatusPanelStyle(s.latestRisk.overallStatus);

            setPill(envRiskBadge, "ENV: " + s.latestRisk.environmentalRisk, riskToPill(s.latestRisk.environmentalRisk));
            setPill(moveRiskBadge, "MOVE: " + s.latestRisk.movementRisk, riskToPill(s.latestRisk.movementRisk));
            envRiskCardValue.setText(s.latestRisk.environmentalRisk);

            moveStateLabel.setText(s.latestRisk.movementState);
            updateFallBadge(s.latestRisk);
        }

        // Latest reading
        if (s.latestReading != null && s.latestReading.temperature != null) {
            tempValueLabel.setText(String.format("%.1f °C", s.latestReading.temperature));
            heatIndexNoteLabel.setText("Live DHT22 ambient air reading (not body temperature)");
        } else {
            tempValueLabel.setText("-- °C");
            heatIndexNoteLabel.setText("Reading unavailable (invalid DHT22 sample ignored)");
        }

        if (s.latestReading != null && s.latestReading.humidity != null) {
            humidityValueLabel.setText(String.format("%.1f %%", s.latestReading.humidity));
        } else {
            humidityValueLabel.setText("-- %");
        }

        if (s.latestReading != null && s.latestReading.accelerationMagnitude != null) {
            accelMagLabel.setText(String.format("%.2f m/s²", s.latestReading.accelerationMagnitude));
            String impactText = Boolean.TRUE.equals(s.latestReading.impactDetected) ? " | IMPACT DETECTED" : " | Impact: No";
            accelAxesLabel.setText(String.format("X: %.2f | Y: %.2f | Z: %.2f%s",
                    s.latestReading.accelerationX, s.latestReading.accelerationY, s.latestReading.accelerationZ, impactText));
        } else {
            accelMagLabel.setText("-- m/s²");
            accelAxesLabel.setText("X: -- | Y: -- | Z: --");
        }

        if (s.latestReading != null && s.latestReading.gyroscopeMagnitude != null) {
            gyroMagLabel.setText(String.format("%.2f rad/s", s.latestReading.gyroscopeMagnitude));
            gyroAxesLabel.setText(String.format("X: %.2f | Y: %.2f | Z: %.2f",
                    s.latestReading.gyroscopeX, s.latestReading.gyroscopeY, s.latestReading.gyroscopeZ));
        } else {
            gyroMagLabel.setText("-- rad/s");
            gyroAxesLabel.setText("X: -- | Y: -- | Z: --");
        }

        // Charts
        updateSeries(history);
        updateRiskSeries(riskHistory);

        // Alerts
        alertTable.setItems(FXCollections.observableArrayList(alerts));

        // System diagnostics
        if (s.device != null) {
            String muteText = Boolean.TRUE.equals(s.device.buzzerMuted) ? "MUTED" : "SOUND ARMED";
            sysEsp32Label.setText("ESP32: " + s.device.connectionStatus + " (FW: " + (s.device.firmwareVersion != null ? s.device.firmwareVersion : "--") + ")");
            sysDht22Label.setText("DHT22 Sensor: " + s.device.dht22Status);
            sysMpuLabel.setText("MPU Sensor: " + s.device.mpuStatus + " (" + s.device.mpuModel + ")");
            sysOledBuzzerLabel.setText("OLED: " + s.device.oledStatus + " | Buzzer: " + s.device.buzzerStatus + " (" + muteText + ")");
            sysLastUpdateLabel.setText("Last Hardware Telemetry: " + formatInstant(s.device.lastCommunicationAt));
        }
        updateBuzzerCommand(buzzerCommand,
                s.device != null ? s.device.buzzerMuted : null);
        updateNotification(notification);
        if (s.systemHealth != null) {
            sysBackendDbLabel.setText("Backend: CONNECTED | MySQL: " + (s.systemHealth.databaseConnected ? "CONNECTED" : "ERROR"));
            sysCountsLabel.setText("Readings: " + s.systemHealth.totalReadings
                    + " | Alerts: " + s.systemHealth.totalAlerts
                    + " (Unack: " + s.systemHealth.unacknowledgedAlerts + ")");
        }
        if (s.edgeAiMetadata != null) {
            sysEdgeAiLabel.setText("Engine: " + s.edgeAiMetadata.currentEngine + " | " + s.edgeAiMetadata.statusDescription);
        }
    }

    private void updateBuzzerCommand(BuzzerCommand c, Boolean deviceMuted) {
        String deviceText = deviceMuted == null ? "unknown"
                : (deviceMuted ? "MUTED" : "SOUND ARMED");
        if (c == null) {
            buzzerCmdLabel.setText("Buzzer hardware: " + deviceText + " | no command issued this session");
            return;
        }
        String msg = (c.message != null && !c.message.isBlank()) ? " | " + c.message : "";
        buzzerCmdLabel.setText("Buzzer " + c.action + ": " + c.status
                + " via " + c.transport
                + " | hardware: " + deviceText + msg);
    }

    private void updateNotification(NotificationStatus n) {
        if (n == null) {
            sysSmsLabel.setText("SMS / Notify: no notifications recorded yet");
            return;
        }
        StringBuilder sb = new StringBuilder("SMS / Notify: ")
                .append(n.status)
                .append(" | provider ").append(n.provider != null ? n.provider : "--");
        if (n.recipientMasked != null && !n.recipientMasked.isBlank()) {
            sb.append(" | to ").append(n.recipientMasked);
        }
        if (n.createdAt != null) {
            sb.append(" | ").append(formatInstant(n.createdAt));
        }
        if (n.errorMessage != null && !n.errorMessage.isBlank()) {
            sb.append(" | error: ").append(n.errorMessage);
        }
        sysSmsLabel.setText(sb.toString());
    }

    private void sendBuzzerCommand(String action) {
        buzzerCmdLabel.setText("Buzzer " + action + ": sending...");
        CompletableFuture.runAsync(() -> {
            try {
                BuzzerCommand c = apiClient.sendBuzzerCommand(action);
                Platform.runLater(() -> updateBuzzerCommand(c, null));
            } catch (Exception ex) {
                Platform.runLater(() -> buzzerCmdLabel.setText(
                        "Buzzer " + action + " FAILED: " + ex.getMessage()));
            }
        });
    }

    private void updateFallBadge(RiskAssessment r) {
        if ("CONFIRMED_FALL".equals(r.movementState)) {
            setPill(fallStateBadge, "FALL EVENT CONFIRMED", "pill-red");
            fallTimestampLabel.setText("Confirmed at: " + formatInstant(r.assessedAt));
        } else if ("POTENTIAL_FALL".equals(r.movementState)) {
            setPill(fallStateBadge, "POTENTIAL FALL DETECTED (CONFIRMING...)", "pill-amber");
            fallTimestampLabel.setText("Detected at: " + formatInstant(r.assessedAt));
        } else if ("UNUSUAL_INACTIVITY".equals(r.movementState)) {
            setPill(fallStateBadge, "UNUSUAL INACTIVITY", "pill-amber");
            fallTimestampLabel.setText("Updated: " + formatInstant(r.assessedAt));
        } else if ("SUDDEN_MOVEMENT".equals(r.movementState)) {
            setPill(fallStateBadge, "SUDDEN MOVEMENT", "pill-amber");
            fallTimestampLabel.setText("Updated: " + formatInstant(r.assessedAt));
        } else if ("SENSOR_UNAVAILABLE".equals(r.movementState)) {
            setPill(fallStateBadge, "SENSOR UNAVAILABLE", "pill-gray");
            fallTimestampLabel.setText("Detection timestamp: --");
        } else {
            setPill(fallStateBadge, "NO UNUSUAL MOVEMENT", "pill-green");
            fallTimestampLabel.setText("Checked: " + formatInstant(r.assessedAt));
        }
    }

    private void updateSeries(List<SensorReading> history) {
        tempSeries.getData().clear();
        humiditySeries.getData().clear();
        accelSeries.getData().clear();
        gyroSeries.getData().clear();
        for (SensorReading r : history) {
            String t = formatInstant(r.recordedAt);
            if (r.temperature != null) tempSeries.getData().add(new XYChart.Data<>(t, r.temperature));
            if (r.humidity != null) humiditySeries.getData().add(new XYChart.Data<>(t, r.humidity));
            if (r.accelerationMagnitude != null) accelSeries.getData().add(new XYChart.Data<>(t, r.accelerationMagnitude));
            if (r.gyroscopeMagnitude != null) gyroSeries.getData().add(new XYChart.Data<>(t, r.gyroscopeMagnitude));
        }
    }

    private void updateRiskSeries(List<RiskAssessment> riskHistory) {
        riskSeries.getData().clear();
        for (RiskAssessment r : riskHistory) {
            int val = switch (r.overallRisk) {
                case "NORMAL" -> 0;
                case "WARNING" -> 1;
                case "CRITICAL" -> 2;
                default -> -1;
            };
            riskSeries.getData().add(new XYChart.Data<>(formatInstant(r.assessedAt), val));
        }
    }

    private void applyOfflineState(String error) {
        setPill(liveIndicatorLabel, "BACKEND OFFLINE", "pill-red");
        setPill(esp32HeaderPill, "ESP32: UNKNOWN", "pill-gray");
        applyStatusPanelStyle("SENSOR_ERROR");
        overallStatusTitle.setText("SENSOR ERROR - BACKEND UNREACHABLE");
        overallActionLabel.setText("Cannot reach SURAKSHA-X backend: " + error);
        sysBackendDbLabel.setText("Backend: DISCONNECTED | MySQL: UNKNOWN");
        sysSmsLabel.setText("SMS / Notify: backend offline");
        buzzerCmdLabel.setText("Buzzer command: backend offline");
    }

    private void openThresholdDialog() {
        CompletableFuture.supplyAsync(() -> {
            try {
                return apiClient.fetchThresholds();
            } catch (Exception e) {
                return null;
            }
        }).thenAccept(cfg -> Platform.runLater(() -> {
            if (cfg == null) {
                new Alert(Alert.AlertType.ERROR, "Unable to load thresholds from backend.").showAndWait();
                return;
            }
            Dialog<ButtonType> dialog = new Dialog<>();
            dialog.setTitle("SURAKSHA-X Thresholds (Prototype - not certified safety limits)");
            GridPane grid = new GridPane();
            grid.setHgap(10);
            grid.setVgap(8);
            grid.setPadding(new Insets(12));

            TextField tempWarn = new TextField(String.valueOf(cfg.tempWarningC));
            TextField tempClear = new TextField(String.valueOf(cfg.tempClearC));
            TextField humWarn = new TextField(String.valueOf(cfg.humidityHighWarning));
            TextField humClear = new TextField(String.valueOf(cfg.humidityHighClear));
            TextField impactAccel = new TextField(String.valueOf(cfg.impactAccelThreshold));
            TextField fallConfirmSec = new TextField(String.valueOf(cfg.fallConfirmationSeconds));
            TextField cooldownSec = new TextField(String.valueOf(cfg.alertCooldownSeconds));

            grid.addRow(0, new Label("Temp Warning (°C, warn at >=):"), tempWarn);
            grid.addRow(1, new Label("Temp Clear (°C, clear at <=):"), tempClear);
            grid.addRow(2, new Label("RH Warning (%, warn at >=):"), humWarn);
            grid.addRow(3, new Label("RH Clear (%, clear at <=):"), humClear);
            grid.addRow(4, new Label("Impact Accel (m/s²):"), impactAccel);
            grid.addRow(5, new Label("Fall Confirmation (s):"), fallConfirmSec);
            grid.addRow(6, new Label("Alert Cooldown (s):"), cooldownSec);
            grid.addRow(7, new Label(""), new Label("Prototype thresholds; DHT22 reads ambient air, not body temperature."));

            dialog.getDialogPane().setContent(grid);
            dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            dialog.showAndWait().ifPresent(bt -> {
                if (bt == ButtonType.OK) {
                    try {
                        cfg.tempWarningC = Double.parseDouble(tempWarn.getText());
                        cfg.tempClearC = Double.parseDouble(tempClear.getText());
                        cfg.humidityHighWarning = Double.parseDouble(humWarn.getText());
                        cfg.humidityHighClear = Double.parseDouble(humClear.getText());
                        cfg.impactAccelThreshold = Double.parseDouble(impactAccel.getText());
                        cfg.fallConfirmationSeconds = Integer.parseInt(fallConfirmSec.getText());
                        cfg.alertCooldownSeconds = Integer.parseInt(cooldownSec.getText());
                        runAsync(() -> apiClient.updateThresholds(cfg));
                    } catch (NumberFormatException ignored) {
                    }
                }
            });
        }));
    }

    private void applyStatusPanelStyle(String status) {
        overallStatusPanel.getStyleClass().removeAll(
                "status-panel-safe", "status-panel-warning", "status-panel-critical", "status-panel-error");
        String cls = switch (status) {
            case "SAFE" -> "status-panel-safe";
            case "WARNING" -> "status-panel-warning";
            case "CRITICAL" -> "status-panel-critical";
            default -> "status-panel-error";
        };
        overallStatusPanel.getStyleClass().add(cls);
    }

    private VBox createCard(String titleText) {
        VBox box = new VBox(6);
        box.getStyleClass().add("card");
        Label title = new Label(titleText);
        title.getStyleClass().add("card-title");
        box.getChildren().add(title);
        return box;
    }

    private Label createPill(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().addAll("pill", styleClass);
        return label;
    }

    private void setPill(Label label, String text, String styleClass) {
        label.setText(text);
        label.getStyleClass().removeAll("pill-green", "pill-amber", "pill-red", "pill-blue", "pill-gray");
        label.getStyleClass().add(styleClass);
    }

    private String riskToPill(String risk) {
        return switch (risk) {
            case "NORMAL" -> "pill-green";
            case "WARNING" -> "pill-amber";
            case "CRITICAL" -> "pill-red";
            default -> "pill-gray";
        };
    }

    private String formatInstant(Instant instant) {
        if (instant == null) return "--";
        return SHORT_TIME_FMT.format(instant.atZone(ZoneId.systemDefault()));
    }

    private void runAsync(ThrowingRunnable action) {
        CompletableFuture.runAsync(() -> {
            try {
                action.run();
                refreshAllData();
            } catch (Exception ignored) {
            }
        });
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    public static void main(String[] args) {
        launch(args);
    }
}
