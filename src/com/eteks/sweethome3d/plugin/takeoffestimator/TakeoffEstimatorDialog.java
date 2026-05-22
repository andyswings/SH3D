package com.eteks.sweethome3d.plugin.takeoffestimator;

import javax.swing.*;
import javax.swing.event.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.math.*;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;

import com.eteks.sweethome3d.model.*;
import com.eteks.sweethome3d.viewcontroller.HomeController;

/**
 * Premium Swing Dialog for Sweet Home 3D Takeoff & Cost Estimator.
 */
public class TakeoffEstimatorDialog extends JDialog {
    private final Home home;
    private final HomeController controller;
    private static final DecimalFormat dfMoney = new DecimalFormat("$#,##0.00");
    private static final DecimalFormat dfArea = new DecimalFormat("#,##0.00 m²");
    private static final DecimalFormat dfLength = new DecimalFormat("#,##0.00 m");

    // UI State / User Inputs (Rates in USD)
    private double paintRate = 12.50;      // per m² of net wall surface (both sides usually, but we estimate per wall face area)
    private double flooringRate = 45.00;   // per m² of room floor area
    private double baseboardRate = 8.00;   // per m of room perimeter

    // Dynamic cost tables data models
    private DefaultTableModel wallsModel;
    private DefaultTableModel roomsModel;
    private DefaultTableModel furnitureModel;

    // GUI Components for Live Updates
    private JTextField txtPaintRate;
    private JTextField txtFlooringRate;
    private JTextField txtBaseboardRate;

    private JLabel lblTotalPaintCost;
    private JLabel lblTotalFlooringCost;
    private JLabel lblTotalBaseboardCost;
    private JLabel lblTotalFurnitureCost;
    private JLabel lblTotalProjectBudget;

    // Cached totals
    private double totalPaintArea = 0;
    private double totalFlooringArea = 0;
    private double totalBaseboardLength = 0;
    private double totalFurnitureCostVal = 0;

    public TakeoffEstimatorDialog(Home home, HomeController controller) {
        super(Frame.getFrames().length > 0 ? Frame.getFrames()[0] : null, "Material Takeoff & Cost Estimator", false);
        this.home = home;
        this.controller = controller;

        initComponents();
        loadData();
    }

    private void initComponents() {
        setSize(950, 700);
        setLocationRelativeTo(getOwner());
        setLayout(new BorderLayout());
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        // --- HEADER PANEL (Premium Dark Blue Theme) ---
        JPanel headerPanel = new JPanel(new BorderLayout());
        headerPanel.setBackground(new Color(23, 37, 84)); // Deep Navy Blue
        headerPanel.setBorder(BorderFactory.createEmptyBorder(15, 20, 15, 20));

        JPanel titleSubPanel = new JPanel(new GridLayout(2, 1, 2, 2));
        titleSubPanel.setOpaque(false);
        JLabel lblTitle = new JLabel("Material Takeoff & Budget Estimator");
        lblTitle.setFont(new Font("SansSerif", Font.BOLD, 22));
        lblTitle.setForeground(Color.WHITE);
        JLabel lblSub = new JLabel("Automated 2D geometric takeoff, live costs, and reporting for Sweet Home 3D");
        lblSub.setFont(new Font("SansSerif", Font.PLAIN, 12));
        lblSub.setForeground(new Color(191, 219, 254)); // Light blue-gray

        titleSubPanel.add(lblTitle);
        titleSubPanel.add(lblSub);
        headerPanel.add(titleSubPanel, BorderLayout.WEST);

        JButton btnRefresh = new JButton("Refresh Data");
        btnRefresh.setFont(new Font("SansSerif", Font.BOLD, 12));
        btnRefresh.setBackground(new Color(37, 99, 235));
        btnRefresh.setForeground(Color.WHITE);
        btnRefresh.setFocusPainted(false);
        btnRefresh.addActionListener(e -> loadData());
        headerPanel.add(btnRefresh, BorderLayout.EAST);

        add(headerPanel, BorderLayout.NORTH);

        // --- MAIN TABS (JTabbedPane) ---
        JTabbedPane tabbedPane = new JTabbedPane();
        tabbedPane.setFont(new Font("SansSerif", Font.BOLD, 13));

        // Tab 1: Walls Panel
        tabbedPane.addTab("Walls Takeoff", createWallsPanel());

        // Tab 2: Rooms Panel
        tabbedPane.addTab("Rooms & Floors", createRoomsPanel());

        // Tab 3: Furniture Panel
        tabbedPane.addTab("Furniture & Items", createFurniturePanel());

        // Tab 4: Summary Panel
        tabbedPane.addTab("Budget Summary & Export", createSummaryPanel());

        add(tabbedPane, BorderLayout.CENTER);
    }

    private JPanel createWallsPanel() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        // Table
        String[] columns = {"Wall ID", "Level", "Length (m)", "Thickness (cm)", "Height (m)", "Gross Area (m²)", "Deductions (m²)", "Net Area (m²)"};
        wallsModel = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int col) { return false; }
        };
        JTable table = new JTable(wallsModel);
        styleTable(table);
        panel.add(new JScrollPane(table), BorderLayout.CENTER);

        // Paint Rates Control Panel
        JPanel ratesPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 15, 5));
        ratesPanel.setBorder(BorderFactory.createTitledBorder("Wall Painting / Drywall Estimation"));
        ratesPanel.setBackground(new Color(248, 250, 252));

        ratesPanel.add(new JLabel("Paint Rate per m²:"));
        txtPaintRate = new JTextField(String.format("%.2f", paintRate), 8);
        txtPaintRate.getDocument().addDocumentListener(new RateChangeListener());
        ratesPanel.add(txtPaintRate);

        lblTotalPaintCost = new JLabel("Paint Cost: $0.00");
        lblTotalPaintCost.setFont(new Font("SansSerif", Font.BOLD, 13));
        lblTotalPaintCost.setForeground(new Color(30, 41, 59));
        ratesPanel.add(Box.createHorizontalStrut(20));
        ratesPanel.add(lblTotalPaintCost);

        panel.add(ratesPanel, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createRoomsPanel() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        // Table
        String[] columns = {"Room Name", "Level", "Floor Area (m²)", "Baseboard Perimeter (m)"};
        roomsModel = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int col) { return false; }
        };
        JTable table = new JTable(roomsModel);
        styleTable(table);
        panel.add(new JScrollPane(table), BorderLayout.CENTER);

        // Flooring & Trim Control Panel
        JPanel ratesPanel = new JPanel(new GridBagLayout());
        ratesPanel.setBorder(BorderFactory.createTitledBorder("Flooring & Baseboard Trim Estimation"));
        ratesPanel.setBackground(new Color(248, 250, 252));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 12, 8, 12);
        gbc.anchor = GridBagConstraints.WEST;

        gbc.gridx = 0; gbc.gridy = 0;
        ratesPanel.add(new JLabel("Flooring Rate per m²:"), gbc);
        gbc.gridx = 1;
        txtFlooringRate = new JTextField(String.format("%.2f", flooringRate), 8);
        txtFlooringRate.getDocument().addDocumentListener(new RateChangeListener());
        ratesPanel.add(txtFlooringRate, gbc);

        gbc.gridx = 2;
        lblTotalFlooringCost = new JLabel("Flooring Cost: $0.00");
        lblTotalFlooringCost.setFont(new Font("SansSerif", Font.BOLD, 13));
        ratesPanel.add(lblTotalFlooringCost, gbc);

        gbc.gridx = 0; gbc.gridy = 1;
        ratesPanel.add(new JLabel("Baseboard Trim Rate per m:"), gbc);
        gbc.gridx = 1;
        txtBaseboardRate = new JTextField(String.format("%.2f", baseboardRate), 8);
        txtBaseboardRate.getDocument().addDocumentListener(new RateChangeListener());
        ratesPanel.add(txtBaseboardRate, gbc);

        gbc.gridx = 2;
        lblTotalBaseboardCost = new JLabel("Baseboard Cost: $0.00");
        lblTotalBaseboardCost.setFont(new Font("SansSerif", Font.BOLD, 13));
        ratesPanel.add(lblTotalBaseboardCost, gbc);

        panel.add(ratesPanel, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createFurniturePanel() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        // Table
        String[] columns = {"Item Name", "Catalog ID", "Unit Price ($)", "Quantity", "Total Cost ($)"};
        furnitureModel = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return col == 2; // Allow editing the Unit Price directly in the table!
            }
        };
        JTable table = new JTable(furnitureModel);
        styleTable(table);

        // Listen for user price edits
        furnitureModel.addTableModelListener(e -> {
            if (e.getType() == TableModelEvent.UPDATE && e.getColumn() == 2) {
                int row = e.getFirstRow();
                String name = (String) furnitureModel.getValueAt(row, 0);
                Object valObj = furnitureModel.getValueAt(row, 2);
                try {
                    double newPrice = Double.parseDouble(valObj.toString().replace("$", "").trim());
                    // Find and update item prices in the model
                    for (HomePieceOfFurniture f : home.getFurniture()) {
                        if (!f.isDoorOrWindow() && f.getName().equals(name)) {
                            f.setPrice(BigDecimal.valueOf(newPrice));
                        }
                    }
                    // Recompute total furniture cost and refresh summary
                    updateFurnitureCostsFromTable();
                    recalculateEstimates();
                } catch (NumberFormatException ex) {
                    // Ignore or notify
                }
            }
        });

        panel.add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel infoPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 15, 5));
        lblTotalFurnitureCost = new JLabel("Total Furniture Cost: $0.00");
        lblTotalFurnitureCost.setFont(new Font("SansSerif", Font.BOLD, 14));
        lblTotalFurnitureCost.setForeground(new Color(30, 41, 59));
        infoPanel.add(lblTotalFurnitureCost);
        panel.add(infoPanel, BorderLayout.SOUTH);

        return panel;
    }

    private JPanel createSummaryPanel() {
        JPanel panel = new JPanel(new BorderLayout(20, 20));
        panel.setBorder(BorderFactory.createEmptyBorder(25, 25, 25, 25));

        // Left Side: Breakdown Panel
        JPanel breakdownCard = new JPanel(new GridLayout(5, 2, 10, 15));
        breakdownCard.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(226, 232, 240), 1),
                BorderFactory.createEmptyBorder(20, 20, 20, 20)
        ));
        breakdownCard.setBackground(Color.WHITE);

        JLabel lblPaintHeading = new JLabel("Drywall & Painting:");
        lblPaintHeading.setFont(new Font("SansSerif", Font.BOLD, 14));
        lblTotalPaintCost = new JLabel("$0.00");
        lblTotalPaintCost.setFont(new Font("SansSerif", Font.PLAIN, 14));

        JLabel lblFlooringHeading = new JLabel("Flooring Area Cost:");
        lblFlooringHeading.setFont(new Font("SansSerif", Font.BOLD, 14));
        lblTotalFlooringCost = new JLabel("$0.00");
        lblTotalFlooringCost.setFont(new Font("SansSerif", Font.PLAIN, 14));

        JLabel lblBaseboardHeading = new JLabel("Baseboards & Trim:");
        lblBaseboardHeading.setFont(new Font("SansSerif", Font.BOLD, 14));
        lblTotalBaseboardCost = new JLabel("$0.00");
        lblTotalBaseboardCost.setFont(new Font("SansSerif", Font.PLAIN, 14));

        JLabel lblFurnitureHeading = new JLabel("Furniture & Fixtures:");
        lblFurnitureHeading.setFont(new Font("SansSerif", Font.BOLD, 14));
        lblTotalFurnitureCost = new JLabel("$0.00");
        lblTotalFurnitureCost.setFont(new Font("SansSerif", Font.PLAIN, 14));

        JLabel lblBudgetHeading = new JLabel("TOTAL ESTIMATED BUDGET:");
        lblBudgetHeading.setFont(new Font("SansSerif", Font.BOLD, 16));
        lblBudgetHeading.setForeground(new Color(15, 23, 42));

        lblTotalProjectBudget = new JLabel("$0.00");
        lblTotalProjectBudget.setFont(new Font("SansSerif", Font.BOLD, 22));
        lblTotalProjectBudget.setForeground(new Color(21, 128, 61)); // Forest Green

        breakdownCard.add(lblPaintHeading);
        breakdownCard.add(lblTotalPaintCost);
        breakdownCard.add(lblFlooringHeading);
        breakdownCard.add(lblTotalFlooringCost);
        breakdownCard.add(lblBaseboardHeading);
        breakdownCard.add(lblTotalBaseboardCost);
        breakdownCard.add(lblFurnitureHeading);
        breakdownCard.add(lblTotalFurnitureCost);
        breakdownCard.add(lblBudgetHeading);
        breakdownCard.add(lblTotalProjectBudget);

        panel.add(breakdownCard, BorderLayout.CENTER);

        // Right Side: Action Exporters
        JPanel actionsPanel = new JPanel(new GridLayout(3, 1, 10, 15));
        actionsPanel.setPreferredSize(new Dimension(280, 0));

        JButton btnHtml = new JButton("Export Beautiful HTML Report");
        btnHtml.setFont(new Font("SansSerif", Font.BOLD, 13));
        btnHtml.setBackground(new Color(5, 150, 105)); // Emerald Green
        btnHtml.setForeground(Color.WHITE);
        btnHtml.setFocusPainted(false);
        btnHtml.addActionListener(e -> exportReport("HTML"));

        JButton btnCsv = new JButton("Export CSV Spreadsheet");
        btnCsv.setFont(new Font("SansSerif", Font.BOLD, 13));
        btnCsv.setBackground(new Color(217, 119, 6)); // Amber
        btnCsv.setForeground(Color.WHITE);
        btnCsv.setFocusPainted(false);
        btnCsv.addActionListener(e -> exportReport("CSV"));

        JButton btnJson = new JButton("Export JSON Takeoff Data");
        btnJson.setFont(new Font("SansSerif", Font.BOLD, 13));
        btnJson.setBackground(new Color(79, 70, 229)); // Indigo
        btnJson.setForeground(Color.WHITE);
        btnJson.setFocusPainted(false);
        btnJson.addActionListener(e -> exportReport("JSON"));

        actionsPanel.add(btnHtml);
        actionsPanel.add(btnCsv);
        actionsPanel.add(btnJson);

        panel.add(actionsPanel, BorderLayout.EAST);
        return panel;
    }

    private void styleTable(JTable table) {
        table.setRowHeight(25);
        table.setFont(new Font("SansSerif", Font.PLAIN, 12));
        table.getTableHeader().setFont(new Font("SansSerif", Font.BOLD, 12));
        table.getTableHeader().setBackground(new Color(241, 245, 249));
        table.setGridColor(new Color(226, 232, 240));
        table.setSelectionBackground(new Color(219, 234, 254));
        table.setSelectionForeground(Color.BLACK);
    }

    /**
     * Extracts and calculates wall surface areas (deducting openings), room floor/trim details, and furniture.
     */
    private void loadData() {
        wallsModel.setRowCount(0);
        roomsModel.setRowCount(0);
        furnitureModel.setRowCount(0);

        totalPaintArea = 0;
        totalFlooringArea = 0;
        totalBaseboardLength = 0;
        totalFurnitureCostVal = 0;

        // 1. Walls Takeoff
        List<Wall> walls = new ArrayList<>(home.getWalls());
        List<HomePieceOfFurniture> furniture = new ArrayList<>(home.getFurniture());
        int wallCounter = 1;

        for (Wall wall : walls) {
            float lenM = wall.getLength() / 100.0f;
            float thicknessCm = wall.getThickness();
            float heightM = (wall.getHeight() != null ? wall.getHeight() : home.getWallHeight()) / 100.0f;

            double grossArea = lenM * heightM; // One face surface area
            double deductions = 0.0;

            // Detect doors/windows cutting through this wall
            float x1 = wall.getXStart();
            float y1 = wall.getYStart();
            float x2 = wall.getXEnd();
            float y2 = wall.getYEnd();
            float dx = x2 - x1;
            float dy = y2 - y1;
            double L2 = dx*dx + dy*dy;

            for (HomePieceOfFurniture f : furniture) {
                if (f.isDoorOrWindow() && f.isVisible()) {
                    // Check if on same level
                    if (wall.getLevel() != null && f.getLevel() != null && !wall.getLevel().equals(f.getLevel())) {
                        continue;
                    }

                    // Project center (xf, yf) on wall segment
                    float xf = f.getX();
                    float yf = f.getY();

                    if (L2 > 0) {
                        double u = ((xf - x1)*dx + (yf - y1)*dy) / L2;
                        if (u >= 0.0 && u <= 1.0) {
                            double px = x1 + u*dx;
                            double py = y1 + u*dy;
                            double dist = Math.sqrt((xf - px)*(xf - px) + (yf - py)*(yf - py));

                            // If distance to wall center line is less than half wall thickness + tolerance (12cm)
                            if (dist <= (thicknessCm / 2.0 + 12.0)) {
                                double widthM = f.getWidth() / 100.0;
                                double heightFM = f.getHeight() / 100.0;
                                deductions += (widthM * heightFM);
                            }
                        }
                    }
                }
            }

            // A wall has two faces. Standard painting calculation is done per face. We sum both faces for double area.
            // However, to keep it standard, we compute Net Area for one face, and we will double it when we calculate Paint Area
            // since walls are usually painted on both sides.
            double netArea = Math.max(0.0, grossArea - deductions);
            totalPaintArea += (netArea * 2.0); // We double it for both faces!

            String levelName = wall.getLevel() != null ? wall.getLevel().getName() : "Base";
            wallsModel.addRow(new Object[]{
                    "Wall " + (wallCounter++),
                    levelName,
                    dfLength.format(lenM),
                    String.format("%.1f cm", thicknessCm),
                    dfLength.format(heightM),
                    dfLength.format(grossArea).replace(" m", ""),
                    dfLength.format(deductions).replace(" m", ""),
                    dfLength.format(netArea).replace(" m", "")
            });
        }

        // 2. Rooms Takeoff
        List<Room> rooms = new ArrayList<>(home.getRooms());
        for (Room room : rooms) {
            double areaM2 = room.getArea() / 10000.0; // cm² to m²
            totalFlooringArea += areaM2;

            // Room perimeter (baseboard trim)
            float perimeterCm = 0;
            float[][] pts = room.getPoints();
            if (pts.length > 1) {
                for (int i = 0; i < pts.length; i++) {
                    float[] p1 = pts[i];
                    float[] p2 = pts[(i + 1) % pts.length];
                    perimeterCm += Math.sqrt((p2[0]-p1[0])*(p2[0]-p1[0]) + (p2[1]-p1[1])*(p2[1]-p1[1]));
                }
            }
            double perimeterM = perimeterCm / 100.0;
            totalBaseboardLength += perimeterM;

            String levelName = room.getLevel() != null ? room.getLevel().getName() : "Base";
            roomsModel.addRow(new Object[]{
                    room.getName() != null && !room.getName().trim().isEmpty() ? room.getName() : "Unnamed Room",
                    levelName,
                    dfLength.format(areaM2).replace(" m", ""),
                    dfLength.format(perimeterM).replace(" m", "")
            });
        }

        // 3. Furniture Takeoff
        Map<String, FurnitureGroup> groupedFurniture = new LinkedHashMap<>();
        for (HomePieceOfFurniture f : furniture) {
            if (!f.isDoorOrWindow() && f.isVisible()) {
                String name = f.getName();
                String catalogId = f.getCatalogId() != null ? f.getCatalogId() : "Custom";
                BigDecimal price = f.getPrice() != null ? f.getPrice() : BigDecimal.ZERO;

                String key = name + "||" + catalogId;
                if (!groupedFurniture.containsKey(key)) {
                    groupedFurniture.put(key, new FurnitureGroup(name, catalogId, price));
                } else {
                    groupedFurniture.get(key).increment();
                }
            }
        }

        for (FurnitureGroup group : groupedFurniture.values()) {
            double totalGroupCost = group.unitPrice.doubleValue() * group.quantity;
            totalFurnitureCostVal += totalGroupCost;

            furnitureModel.addRow(new Object[]{
                    group.name,
                    group.catalogId,
                    dfMoney.format(group.unitPrice),
                    group.quantity,
                    dfMoney.format(totalGroupCost)
            });
        }

        recalculateEstimates();
    }

    private void updateFurnitureCostsFromTable() {
        totalFurnitureCostVal = 0;
        for (int i = 0; i < furnitureModel.getRowCount(); i++) {
            try {
                String priceStr = furnitureModel.getValueAt(i, 2).toString().replace("$", "").trim();
                double unitPrice = Double.parseDouble(priceStr);
                int qty = Integer.parseInt(furnitureModel.getValueAt(i, 3).toString());
                double total = unitPrice * qty;
                furnitureModel.setValueAt(dfMoney.format(total), i, 4);
                totalFurnitureCostVal += total;
            } catch (Exception ex) {
                // Ignore parsing errors
            }
        }
    }

    private void recalculateEstimates() {
        // Read user rates safely
        try {
            paintRate = Double.parseDouble(txtPaintRate.getText().trim());
        } catch (Exception e) {}
        try {
            flooringRate = Double.parseDouble(txtFlooringRate.getText().trim());
        } catch (Exception e) {}
        try {
            baseboardRate = Double.parseDouble(txtBaseboardRate.getText().trim());
        } catch (Exception e) {}

        double paintCost = totalPaintArea * paintRate;
        double flooringCost = totalFlooringArea * flooringRate;
        double baseboardCost = totalBaseboardLength * baseboardRate;
        double grandTotal = paintCost + flooringCost + baseboardCost + totalFurnitureCostVal;

        // Update Labels
        lblTotalPaintCost.setText("Paint Cost: " + dfMoney.format(paintCost));
        lblTotalFlooringCost.setText("Flooring Cost: " + dfMoney.format(flooringCost));
        lblTotalBaseboardCost.setText("Baseboard Cost: " + dfMoney.format(baseboardCost));
        lblTotalFurnitureCost.setText("Total Furniture Cost: " + dfMoney.format(totalFurnitureCostVal));
        lblTotalProjectBudget.setText(dfMoney.format(grandTotal));
    }

    private void exportReport(String format) {
        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setDialogTitle("Export Takeoff & Cost Estimate");
        String extension = format.toLowerCase();
        fileChooser.setSelectedFile(new File(home.getName() != null ? home.getName() + "_takeoff." + extension : "home_takeoff." + extension));

        int result = fileChooser.showSaveDialog(this);
        if (result == JFileChooser.APPROVE_OPTION) {
            File targetFile = fileChooser.getSelectedFile();
            try {
                if (format.equals("HTML")) {
                    writeHtmlReport(targetFile);
                } else if (format.equals("CSV")) {
                    writeCsvReport(targetFile);
                } else if (format.equals("JSON")) {
                    writeJsonReport(targetFile);
                }
                JOptionPane.showMessageDialog(this, format + " Report successfully exported to:\n" + targetFile.getAbsolutePath(), "Export Success", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception e) {
                JOptionPane.showMessageDialog(this, "Error exporting file:\n" + e.getMessage(), "Export Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void writeHtmlReport(File file) throws IOException {
        BufferedWriter writer = new BufferedWriter(new FileWriter(file));
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm");
        String currentDateStr = sdf.format(new Date());

        double paintCost = totalPaintArea * paintRate;
        double flooringCost = totalFlooringArea * flooringRate;
        double baseboardCost = totalBaseboardLength * baseboardRate;
        double grandTotal = paintCost + flooringCost + baseboardCost + totalFurnitureCostVal;

        writer.write("<!DOCTYPE html>\n<html>\n<head>\n");
        writer.write("<meta charset=\"utf-8\">\n<title>Material Takeoff & Cost Estimate - " + (home.getName() != null ? home.getName() : "Sweet Home 3D Plan") + "</title>\n");
        writer.write("<link href=\"https://fonts.googleapis.com/css2?family=Inter:wght@300;400;500;600;700&display=swap\" rel=\"stylesheet\">\n");
        writer.write("<style>\n");
        writer.write("  :root {\n");
        writer.write("    --primary-navy: #0f172a;\n");
        writer.write("    --brand-blue: #2563eb;\n");
        writer.write("    --brand-green: #16a34a;\n");
        writer.write("    --bg-slate: #f8fafc;\n");
        writer.write("    --text-dark: #334155;\n");
        writer.write("  }\n");
        writer.write("  body { font-family: 'Inter', sans-serif; background-color: var(--bg-slate); color: var(--text-dark); margin: 0; padding: 40px; }\n");
        writer.write("  .container { max-width: 1100px; margin: 0 auto; background: white; border-radius: 12px; box-shadow: 0 10px 15px -3px rgba(0,0,0,0.05); padding: 40px; }\n");
        writer.write("  .header { display: flex; justify-content: space-between; align-items: center; border-bottom: 2px solid #f1f5f9; padding-bottom: 30px; margin-bottom: 30px; }\n");
        writer.write("  .header-left h1 { margin: 0 0 5px 0; font-size: 28px; color: var(--primary-navy); }\n");
        writer.write("  .header-left p { margin: 0; font-size: 14px; color: #64748b; }\n");
        writer.write("  .header-right { text-align: right; }\n");
        writer.write("  .header-right .date { font-size: 13px; color: #94a3b8; }\n");
        writer.write("  .cards { display: grid; grid-template-columns: repeat(4, 1fr); gap: 20px; margin-bottom: 40px; }\n");
        writer.write("  .card { background: var(--bg-slate); border: 1px solid #e2e8f0; border-radius: 10px; padding: 20px; text-align: center; }\n");
        writer.write("  .card h3 { margin: 0 0 10px 0; font-size: 13px; text-transform: uppercase; color: #64748b; letter-spacing: 0.05em; }\n");
        writer.write("  .card .val { font-size: 22px; font-weight: 700; color: var(--primary-navy); }\n");
        writer.write("  .card.highlight { background: #f0fdf4; border-color: #bbf7d0; }\n");
        writer.write("  .card.highlight .val { color: var(--brand-green); font-size: 26px; }\n");
        writer.write("  h2 { font-size: 20px; color: var(--primary-navy); border-left: 4px solid var(--brand-blue); padding-left: 10px; margin: 40px 0 20px 0; }\n");
        writer.write("  table { width: 100%; border-collapse: collapse; margin-bottom: 30px; }\n");
        writer.write("  th, td { padding: 12px 16px; text-align: left; border-bottom: 1px solid #e2e8f0; }\n");
        writer.write("  th { background-color: var(--bg-slate); font-weight: 600; color: #475569; }\n");
        writer.write("  tr:hover { background-color: #fafafa; }\n");
        writer.write("  .footer { text-align: center; font-size: 12px; color: #94a3b8; margin-top: 50px; border-top: 1px solid #f1f5f9; padding-top: 20px; }\n");
        writer.write("</style>\n</head>\n<body>\n");

        writer.write("<div class=\"container\">\n");
        writer.write("  <div class=\"header\">\n");
        writer.write("    <div class=\"header-left\">\n");
        writer.write("      <h1>Material Takeoff &amp; Budget Estimate</h1>\n");
        writer.write("      <p>Project: " + (home.getName() != null ? home.getName() : "Sweet Home 3D Plan") + "</p>\n");
        writer.write("    </div>\n");
        writer.write("    <div class=\"header-right\">\n");
        writer.write("      <p class=\"date\">Generated: " + currentDateStr + "</p>\n");
        writer.write("    </div>\n");
        writer.write("  </div>\n");

        writer.write("  <div class=\"cards\">\n");
        writer.write("    <div class=\"card highlight\">\n");
        writer.write("      <h3>Estimated Budget</h3>\n");
        writer.write("      <div class=\"val\">" + dfMoney.format(grandTotal) + "</div>\n");
        writer.write("    </div>\n");
        writer.write("    <div class=\"card\">\n");
        writer.write("      <h3>Net Wall Area</h3>\n");
        writer.write("      <div class=\"val\">" + String.format("%.2f m²", totalPaintArea / 2.0) + "</div>\n");
        writer.write("    </div>\n");
        writer.write("    <div class=\"card\">\n");
        writer.write("      <h3>Flooring Area</h3>\n");
        writer.write("      <div class=\"val\">" + dfArea.format(totalFlooringArea) + "</div>\n");
        writer.write("    </div>\n");
        writer.write("    <div class=\"card\">\n");
        writer.write("      <h3>Trim Length</h3>\n");
        writer.write("      <div class=\"val\">" + dfLength.format(totalBaseboardLength) + "</div>\n");
        writer.write("    </div>\n");
        writer.write("  </div>\n");

        // Breakdown Table
        writer.write("  <h2>Cost Breakdown Summary</h2>\n");
        writer.write("  <table>\n");
        writer.write("    <thead>\n");
        writer.write("      <tr><th>Category</th><th>Quantity / Area</th><th>Estimated Rate</th><th>Sub-Total</th></tr>\n");
        writer.write("    </thead>\n");
        writer.write("    <tbody>\n");
        writer.write("      <tr><td>Wall Painting / Drywall (both sides)</td><td>" + dfArea.format(totalPaintArea) + "</td><td>" + dfMoney.format(paintRate) + " / m²</td><td>" + dfMoney.format(paintCost) + "</td></tr>\n");
        writer.write("      <tr><td>Flooring Installation</td><td>" + dfArea.format(totalFlooringArea) + "</td><td>" + dfMoney.format(flooringRate) + " / m²</td><td>" + dfMoney.format(flooringCost) + "</td></tr>\n");
        writer.write("      <tr><td>Baseboard Trim / Moldings</td><td>" + dfLength.format(totalBaseboardLength) + "</td><td>" + dfMoney.format(baseboardRate) + " / m</td><td>" + dfMoney.format(baseboardCost) + "</td></tr>\n");
        writer.write("      <tr><td>Furniture &amp; Equipment Takeoff</td><td>-</td><td>Grouped Items</td><td>" + dfMoney.format(totalFurnitureCostVal) + "</td></tr>\n");
        writer.write("      <tr style=\"font-weight: bold; background: #fafafa;\"><td>Total Project Budget</td><td>-</td><td>-</td><td>" + dfMoney.format(grandTotal) + "</td></tr>\n");
        writer.write("    </tbody>\n");
        writer.write("  </table>\n");

        // Walls Details
        writer.write("  <h2>Wall Dimensions &amp; Deduction Details</h2>\n");
        writer.write("  <table>\n");
        writer.write("    <thead>\n");
        writer.write("      <tr><th>Wall ID</th><th>Level</th><th>Length</th><th>Thickness</th><th>Height</th><th>Gross Area</th><th>Deductions</th><th>Net Area</th></tr>\n");
        writer.write("    </thead>\n");
        writer.write("    <tbody>\n");
        for (int i = 0; i < wallsModel.getRowCount(); i++) {
            writer.write("      <tr>");
            for (int j = 0; j < wallsModel.getColumnCount(); j++) {
                writer.write("<td>" + wallsModel.getValueAt(i, j) + "</td>");
            }
            writer.write("</tr>\n");
        }
        writer.write("    </tbody>\n");
        writer.write("  </table>\n");

        // Rooms Details
        writer.write("  <h2>Room Dimensions</h2>\n");
        writer.write("  <table>\n");
        writer.write("    <thead>\n");
        writer.write("      <tr><th>Room Name</th><th>Level</th><th>Floor Area</th><th>Baseboard Perimeter</th></tr>\n");
        writer.write("    </thead>\n");
        writer.write("    <tbody>\n");
        for (int i = 0; i < roomsModel.getRowCount(); i++) {
            writer.write("      <tr>");
            for (int j = 0; j < roomsModel.getColumnCount(); j++) {
                writer.write("<td>" + roomsModel.getValueAt(i, j) + "</td>");
            }
            writer.write("</tr>\n");
        }
        writer.write("    </tbody>\n");
        writer.write("  </table>\n");

        // Furniture Details
        writer.write("  <h2>Furniture Items</h2>\n");
        writer.write("  <table>\n");
        writer.write("    <thead>\n");
        writer.write("      <tr><th>Item Name</th><th>Catalog ID</th><th>Unit Price</th><th>Quantity</th><th>Total Cost</th></tr>\n");
        writer.write("    </thead>\n");
        writer.write("    <tbody>\n");
        for (int i = 0; i < furnitureModel.getRowCount(); i++) {
            writer.write("      <tr>");
            for (int j = 0; j < furnitureModel.getColumnCount(); j++) {
                writer.write("<td>" + furnitureModel.getValueAt(i, j) + "</td>");
            }
            writer.write("</tr>\n");
        }
        writer.write("    </tbody>\n");
        writer.write("  </table>\n");

        writer.write("  <div class=\"footer\">\n");
        writer.write("    <p>Generated by Sweet Home 3D Takeoff &amp; Cost Estimator Plugin &copy; 2026 Antigravity</p>\n");
        writer.write("  </div>\n");

        writer.write("</div>\n");
        writer.write("</body>\n</html>\n");
        writer.close();
    }

    private void writeCsvReport(File file) throws IOException {
        BufferedWriter writer = new BufferedWriter(new FileWriter(file));

        // Cost Summary
        double paintCost = totalPaintArea * paintRate;
        double flooringCost = totalFlooringArea * flooringRate;
        double baseboardCost = totalBaseboardLength * baseboardRate;
        double grandTotal = paintCost + flooringCost + baseboardCost + totalFurnitureCostVal;

        writer.write("Sweet Home 3D Material Takeoff & Budget Estimate Report\n");
        writer.write("Plan Name," + (home.getName() != null ? home.getName() : "Sweet Home 3D Plan") + "\n\n");

        writer.write("SUMMARY COSTS\n");
        writer.write("Category,Quantity / Area,Rate,Sub-Total\n");
        writer.write("Wall Paint / Drywall (both sides)," + totalPaintArea + " m²," + paintRate + " /m²," + paintCost + "\n");
        writer.write("Flooring," + totalFlooringArea + " m²," + flooringRate + " /m²," + flooringCost + "\n");
        writer.write("Baseboard Trim," + totalBaseboardLength + " m," + baseboardRate + " /m," + baseboardCost + "\n");
        writer.write("Furniture & Fixtures,,," + totalFurnitureCostVal + "\n");
        writer.write("GRAND TOTAL BUDGET,,," + grandTotal + "\n\n");

        // Walls Section
        writer.write("WALL DETAILED TAKEOFF\n");
        writer.write("Wall ID,Level,Length (m),Thickness (cm),Height (m),Gross Area (m²),Deductions (m²),Net Area (m²)\n");
        for (int i = 0; i < wallsModel.getRowCount(); i++) {
            for (int j = 0; j < wallsModel.getColumnCount(); j++) {
                writer.write(csvEscape(wallsModel.getValueAt(i, j).toString()) + (j == wallsModel.getColumnCount() - 1 ? "" : ","));
            }
            writer.write("\n");
        }
        writer.write("\n");

        // Rooms Section
        writer.write("ROOM DETAILED TAKEOFF\n");
        writer.write("Room Name,Level,Floor Area (m²),Baseboard Perimeter (m)\n");
        for (int i = 0; i < roomsModel.getRowCount(); i++) {
            for (int j = 0; j < roomsModel.getColumnCount(); j++) {
                writer.write(csvEscape(roomsModel.getValueAt(i, j).toString()) + (j == roomsModel.getColumnCount() - 1 ? "" : ","));
            }
            writer.write("\n");
        }
        writer.write("\n");

        // Furniture Section
        writer.write("FURNITURE & ITEMS TAKEOFF\n");
        writer.write("Item Name,Catalog ID,Unit Price,Quantity,Total Cost\n");
        for (int i = 0; i < furnitureModel.getRowCount(); i++) {
            for (int j = 0; j < furnitureModel.getColumnCount(); j++) {
                writer.write(csvEscape(furnitureModel.getValueAt(i, j).toString()) + (j == furnitureModel.getColumnCount() - 1 ? "" : ","));
            }
            writer.write("\n");
        }

        writer.close();
    }

    private void writeJsonReport(File file) throws IOException {
        BufferedWriter writer = new BufferedWriter(new FileWriter(file));

        double paintCost = totalPaintArea * paintRate;
        double flooringCost = totalFlooringArea * flooringRate;
        double baseboardCost = totalBaseboardLength * baseboardRate;
        double grandTotal = paintCost + flooringCost + baseboardCost + totalFurnitureCostVal;

        writer.write("{\n");
        writer.write("  \"projectName\": \"" + (home.getName() != null ? jsonEscape(home.getName()) : "Sweet Home 3D Plan") + "\",\n");
        writer.write("  \"date\": \"" + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()) + "\",\n");
        writer.write("  \"rates\": {\n");
        writer.write("    \"paintRate\": " + paintRate + ",\n");
        writer.write("    \"flooringRate\": " + flooringRate + ",\n");
        writer.write("    \"baseboardRate\": " + baseboardRate + "\n");
        writer.write("  },\n");
        writer.write("  \"summary\": {\n");
        writer.write("    \"paintAreaM2\": " + totalPaintArea + ",\n");
        writer.write("    \"paintCost\": " + paintCost + ",\n");
        writer.write("    \"flooringAreaM2\": " + totalFlooringArea + ",\n");
        writer.write("    \"flooringCost\": " + flooringCost + ",\n");
        writer.write("    \"baseboardLengthM\": " + totalBaseboardLength + ",\n");
        writer.write("    \"baseboardCost\": " + baseboardCost + ",\n");
        writer.write("    \"furnitureCost\": " + totalFurnitureCostVal + ",\n");
        writer.write("    \"totalProjectBudget\": " + grandTotal + "\n");
        writer.write("  },\n");

        // Walls list
        writer.write("  \"walls\": [\n");
        for (int i = 0; i < wallsModel.getRowCount(); i++) {
            writer.write("    {\n");
            writer.write("      \"wallId\": \"" + jsonEscape(wallsModel.getValueAt(i, 0).toString()) + "\",\n");
            writer.write("      \"level\": \"" + jsonEscape(wallsModel.getValueAt(i, 1).toString()) + "\",\n");
            writer.write("      \"lengthM\": " + parseDoubleSafely(wallsModel.getValueAt(i, 2)) + ",\n");
            writer.write("      \"thicknessCm\": " + parseDoubleSafely(wallsModel.getValueAt(i, 3)) + ",\n");
            writer.write("      \"heightM\": " + parseDoubleSafely(wallsModel.getValueAt(i, 4)) + ",\n");
            writer.write("      \"grossAreaM2\": " + parseDoubleSafely(wallsModel.getValueAt(i, 5)) + ",\n");
            writer.write("      \"deductionsM2\": " + parseDoubleSafely(wallsModel.getValueAt(i, 6)) + ",\n");
            writer.write("      \"netAreaM2\": " + parseDoubleSafely(wallsModel.getValueAt(i, 7)) + "\n");
            writer.write("    }" + (i == wallsModel.getRowCount() - 1 ? "" : ",") + "\n");
        }
        writer.write("  ],\n");

        // Rooms list
        writer.write("  \"rooms\": [\n");
        for (int i = 0; i < roomsModel.getRowCount(); i++) {
            writer.write("    {\n");
            writer.write("      \"roomName\": \"" + jsonEscape(roomsModel.getValueAt(i, 0).toString()) + "\",\n");
            writer.write("      \"level\": \"" + jsonEscape(roomsModel.getValueAt(i, 1).toString()) + "\",\n");
            writer.write("      \"floorAreaM2\": " + parseDoubleSafely(roomsModel.getValueAt(i, 2)) + ",\n");
            writer.write("      \"perimeterM\": " + parseDoubleSafely(roomsModel.getValueAt(i, 3)) + "\n");
            writer.write("    }" + (i == roomsModel.getRowCount() - 1 ? "" : ",") + "\n");
        }
        writer.write("  ],\n");

        // Furniture list
        writer.write("  \"furniture\": [\n");
        for (int i = 0; i < furnitureModel.getRowCount(); i++) {
            writer.write("    {\n");
            writer.write("      \"itemName\": \"" + jsonEscape(furnitureModel.getValueAt(i, 0).toString()) + "\",\n");
            writer.write("      \"catalogId\": \"" + jsonEscape(furnitureModel.getValueAt(i, 1).toString()) + "\",\n");
            writer.write("      \"unitPrice\": " + parseDoubleSafely(furnitureModel.getValueAt(i, 2)) + ",\n");
            writer.write("      \"quantity\": " + furnitureModel.getValueAt(i, 3) + ",\n");
            writer.write("      \"totalCost\": " + parseDoubleSafely(furnitureModel.getValueAt(i, 4)) + "\n");
            writer.write("    }" + (i == furnitureModel.getRowCount() - 1 ? "" : ",") + "\n");
        }
        writer.write("  ]\n");

        writer.write("}\n");
        writer.close();
    }

    private String csvEscape(String s) {
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    private String jsonEscape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private double parseDoubleSafely(Object val) {
        if (val == null) return 0;
        try {
            String str = val.toString().replaceAll("[^\\d\\.-]", "").trim();
            return Double.parseDouble(str);
        } catch (Exception e) {
            return 0;
        }
    }

    // Listener for live updates of rates
    private class RateChangeListener implements DocumentListener {
        @Override
        public void insertUpdate(DocumentEvent e) { recalculateEstimates(); }
        @Override
        public void removeUpdate(DocumentEvent e) { recalculateEstimates(); }
        @Override
        public void changedUpdate(DocumentEvent e) { recalculateEstimates(); }
    }

    // Helper class for grouping furniture items
    private static class FurnitureGroup {
        final String name;
        final String catalogId;
        BigDecimal unitPrice;
        int quantity;

        FurnitureGroup(String name, String catalogId, BigDecimal unitPrice) {
            this.name = name;
            this.catalogId = catalogId;
            this.unitPrice = unitPrice;
            this.quantity = 1;
        }

        void increment() {
            this.quantity++;
        }
    }
}
