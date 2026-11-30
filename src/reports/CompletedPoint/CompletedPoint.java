package reports.CompletedPoint;

import java.time.LocalDateTime;
import records.CountPeriod.Direction;
import records.CountPeriod.Method;

/***
 * Member 3 owns this report. 
 * It summarizes the extent of recorded completed counting during inclusive user selected dates. 
 * Each row represents 
 * - one point, 
 * - direction, 
 * - and method, 
 * - and displays the point reference,  
 * - current name, 
 * - direction, 
 * - method, 
 * - completed-period count, 
 * - and the earliest and latest qualifying interval starts. 
 * 
 * - Optional filters are point, 
 * - direction, 
 * - method, 
 * - and a nonnegative minimum completed-period count. 
 * 
 * - Blank point  and All category choices impose no corresponding restriction.
 * - The threshold applies to the complete group,  
 * - not individual period rows. 
 * 
 * Only groups with qualifying "Completed" periods appear. 
 * Order is period count  descending, then point reference, direction, and method. 
 * CICReport
 */

public class CompletedPoint {
    private String pointNo;
    private String pointName;
    private Direction directn;
    private Method method;
    private int completedPeriod;
    private LocalDateTime earliestStart;
    private LocalDateTime latestStart;

    public CompletedPoint(String pointNo, String pointName, Direction directn, Method method, 
        int completedPeriod, LocalDateTime earliestStart, LocalDateTime latestStart){

        this.pointNo = pointNo;
        this.pointName = pointName;
        this.directn = directn;
        this.method = method;
        this.completedPeriod = completedPeriod;
        this.earliestStart = earliestStart;
        this.latestStart = latestStart;

    }

    public String getPointNo() { return pointNo; }

    public String getPointName() { return pointName; }

    @Override
    public String toString() {
        return pointNo + 
               " | " + pointName + 
               " | " + directn + 
               " | " + method + 
               " | " + completedPeriod + 
               " | " + earliestStart +
               " | " + latestStart;
    }
}