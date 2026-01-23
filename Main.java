import java.util.*;
import java.text.*;
import java.math.RoundingMode;
enum AttendanceFormat {
    Periods,Days
 }
 class Tools {
    public static String DecimalFormatter(double PercentageToBeFormatted){
        DecimalFormat df = new DecimalFormat("#.##");
        df.setRoundingMode(RoundingMode.HALF_UP);
        return df.format(PercentageToBeFormatted);
    }
    

 }
 class AttendanceCalculator {
 Scanner dc = new Scanner(System.in);
 private double Current_Attendance_Percentage;
 private int TotalPeriods_Conducted;
 private int Periods_Attended;
 private int TotalPeriods_in_a_Day ;
 private AttendanceFormat Current_Format;
 public AttendanceCalculator(){
     this.TotalPeriods_Conducted = 0;
     this.Periods_Attended = 0;
     this.Current_Attendance_Percentage = 0.00;
     this.TotalPeriods_in_a_Day = 0;
     this.Current_Format = AttendanceFormat.Periods;
     
 }
 void InputTaker(int TotalInput,int AttendedInput,int FormatChoice,int Periods_in_a_Day) {
 this.TotalPeriods_Conducted = TotalInput;
 this.Periods_Attended = AttendedInput;
 if(FormatChoice == 1) {
    this.Current_Format = AttendanceFormat.Periods;
 }
 else {
    this.Current_Format = AttendanceFormat.Days;
 }
 this.TotalPeriods_in_a_Day = Periods_in_a_Day;
 this.Current_Attendance_Percentage = ((double)AttendedInput / TotalInput) * 100;
 }
 public void AttdCalc() {
 System.out.println("Your Attendance is " + Tools.DecimalFormatter(Current_Attendance_Percentage) + " % ");
 
 
 }
 public void RequiredPeriodsDisplayer(int RequiredDays,int RequiredPeriods){
    if(RequiredDays == 0) {
 System.out.println("You have to attend "+ (RequiredPeriods % TotalPeriods_in_a_Day) + " Periods");   
 }
 else if((RequiredPeriods % TotalPeriods_in_a_Day) == 0){
    System.out.println("You have to attend " + RequiredDays +" Days");
 }else {

 System.out.println("You have to attend " + (RequiredDays) + " Days and " + (RequiredPeriods % TotalPeriods_in_a_Day) + " periods");
 }

 }
 public boolean custmAttd(int RequiredPercentage) {
 int RequiredDays = 0;
 int RequiredPeriods = 0;

 if(TotalPeriods_Conducted != 0) {
 if(RequiredPercentage == 100) {
 System.out.println("You need to attend every day conducted ");
 return true;
 }
 else if(RequiredPercentage > 100 || RequiredPercentage <0) {
 System.out.println("Invalid Input ");
 return false;
 }
 else {
 if(Current_Format == AttendanceFormat.Periods ){
 if(RequiredPercentage < Current_Attendance_Percentage ) {
 System.out.println("You already exceed the " + RequiredPercentage + " attendance requirement having " + Tools.DecimalFormatter(Current_Attendance_Percentage) + " %");
 }
 else {
 RequiredPeriods = ((RequiredPercentage *TotalPeriods_Conducted ) - (100 * Periods_Attended)) / (100 - RequiredPercentage);
 RequiredDays = RequiredPeriods / TotalPeriods_in_a_Day;
 RequiredPeriodsDisplayer(RequiredDays, RequiredPeriods); 
}
 }
 else {
 if(RequiredPercentage < Current_Attendance_Percentage ) {
 System.out.println("You already exceed the " + RequiredPercentage + " attendance requirement having " + Tools.DecimalFormatter(Current_Attendance_Percentage) + " %");
 }
 else {
 RequiredPeriods = ((RequiredPercentage * (TotalPeriods_Conducted * TotalPeriods_in_a_Day)) - (100 * (Periods_Attended * TotalPeriods_in_a_Day))) / (100 - RequiredPercentage);
 RequiredDays = RequiredPeriods / TotalPeriods_in_a_Day;
 RequiredPeriodsDisplayer(RequiredDays, RequiredPeriods);
 }
 }
 }
 return true;
 }
 else {
 System.out.println("You havent given attendance input yet ");
 return true;
 }
 }
 public boolean inputhandle(int input){
 if(input <= 2 && input > 0) {
 return false;
 }
 else {
 return true;
 }
 
 }
 public void Increment(int input ) {
     try {
 
 double increment = 0;
 if(Current_Format == AttendanceFormat.Periods){
 increment = ((((double)Periods_Attended + (input * TotalPeriods_in_a_Day) ) ) / (TotalPeriods_Conducted + (input * TotalPeriods_in_a_Day)) ) * 100;
 
 
 } else {
 increment = (( ((double)Periods_Attended * TotalPeriods_in_a_Day) + (input * TotalPeriods_in_a_Day) ) / ((TotalPeriods_Conducted * TotalPeriods_in_a_Day) + (input * TotalPeriods_in_a_Day) )) * 100;
 }
 System.out.println("You will have " +Tools.DecimalFormatter(increment) + " % ");
 System.out.println("Increment == + " + Tools.DecimalFormatter(increment - Current_Attendance_Percentage) + " % ");
 System.out.println("Would you like to retain this as default attendance ? ");
 System.out.println("1.Yes");
 System.out.println("2.No");
 int dec = dc.nextInt();
 while(inputhandle(dec)){
    System.out.println("Please Enter correct Input ");
    dec = dc.nextInt();

 }
 if(dec == 1) {
    TotalPeriods_Conducted += (TotalPeriods_in_a_Day * input);
    Periods_Attended += (TotalPeriods_in_a_Day * input );
    Current_Attendance_Percentage = ((double)Periods_Attended / TotalPeriods_Conducted) * 100 ;
   
     
 }
 }
 catch(InputMismatchException e ) {
     System.out.println("Invalid Input : Non-Integer");
     dc.next();
 }
 }
 public void Decrement(int input ) {
     try {
 double Decrement = 0;
 if(Current_Format == AttendanceFormat.Periods){
 Decrement =( ((double)Periods_Attended ) / (TotalPeriods_Conducted + (input * TotalPeriods_in_a_Day)) ) * 100;
 
 
 } else {
 Decrement = (((double)(Periods_Attended * TotalPeriods_in_a_Day)) / ((TotalPeriods_Conducted * TotalPeriods_in_a_Day) + (input * TotalPeriods_in_a_Day) )) * 100;
 }
 System.out.println("You will have " +Tools.DecimalFormatter(Decrement) + " % ");
 System.out.println("Decrement == - " + Tools.DecimalFormatter(Current_Attendance_Percentage-Decrement) + " % ");
 System.out.println("Would you like to retain this as default attendance ? ");
 System.out.println("1.Yes");
 System.out.println("2.No");
 int dec = dc.nextInt();
 while(inputhandle(dec)){
    System.out.println("Please Enter correct Input ");
    dec = dc.nextInt();

 }
 if(dec == 1) {
    TotalPeriods_Conducted += (TotalPeriods_in_a_Day * input);
    Current_Attendance_Percentage = ((double)Periods_Attended / TotalPeriods_Conducted) * 100 ;
 }
 
 }
 catch(InputMismatchException e )
 {
 System.out.println("Invalid Input : Non-Integer");
 dc.next();
 }
 }
 
 
 
 }
 public class Main {

 public static void main(String[] args) {
 Scanner sc = new Scanner(System.in);
 int input = 5;
 int edge_case = 1;
 
 AttendanceFormat Current_Format = AttendanceFormat.Periods;
 AttendanceCalculator user1 = new AttendanceCalculator();
 do {
 System.out.println("Welcome to Attendance Calculator ");
 System.out.println("1.Attendance input");
 System.out.println("2.Display Attendance");
 System.out.println("3.Days Predictor for Attendance");
 System.out.println("4.Attendance Increment and Reduction ");
 System.out.println("0.Exit");
 try{
     
 input = sc.nextInt();
 }
 catch(InputMismatchException e) {
     System.out.println("Invalid Input : Non-Integer Input ");
     sc.next();
 }
 switch(input) {
 case 1:
try {
 System.out.println("Attendance Format");
 System.err.println("1.Periods");
 System.err.println("2.Days");
 int FormatChoice = sc.nextInt();
 while(user1.inputhandle(FormatChoice)) {
 System.out.println("You have entered Wrong input");
 System.err.println("Enter again ");
 FormatChoice = sc.nextInt();
 }
 if(FormatChoice == 1) {
 Current_Format = AttendanceFormat.Periods;
 }
 else {
Current_Format = AttendanceFormat.Days;
 }
 System.out.println("Enter total " +Current_Format );
 int TotalInput = sc.nextInt();
 System.out.println("Enter Attended " + Current_Format);
 int AttendedInput = sc.nextInt();
 System.out.println("Enter The toal no of periods in a day ");
 int TotalPeriods_in_a_Day = sc.nextInt();
 user1.InputTaker(TotalInput, AttendedInput, FormatChoice, TotalPeriods_in_a_Day);
 edge_case = 2;
}
catch(InputMismatchException e) {
    System.out.println("Invalid Input : Non-Integer Input ");
    sc.next();
}
 break;

 case 2:
     try {
 if(edge_case != 2) {
 System.out.println("Please Enter Attendance Input ");
 }
 else {
 user1.AttdCalc();
 }
     }
     catch(InputMismatchException e ) {
         System.out.println("Invalid Input : Non-Integer ");
         sc.next();
     }
 break;
 case 3:
     try {
     
     
    System.out.println("Enter Attendance Requirement : ");
    int req = sc.nextInt();
    while(user1.custmAttd(req) == false) {
    System.out.println("Enter requirement properly ");
    req = sc.nextInt();
     }
     }
     catch(InputMismatchException e ) {
         System.out.println("Invalid Input : Non-Integer ");
         sc.next();
         
     }
 break;
 case 4:
     try {
 System.out.println("Please Choose required option ");
 System.out.println("1.Reduction Calculator");
 System.out.println("2.Increment Calculator");
 int choice = sc.nextInt();
 while(user1.inputhandle(choice)) {
 System.out.println("You have entered Wrong input ");
 choice = sc.nextInt();
 }
 int days = 0;
 if(choice == 1) {
 System.out.println("No of days you plan to Bunk : ");
 days = sc.nextInt();
 user1.Decrement(days);
 
 }
 else {
 System.out.println("No of days you plan to Attend : ");
 days = sc.nextInt();
 user1.Increment(days);
 }
     }
     catch(InputMismatchException e) {
         System.out.println("Invalid Input : Non-Integer Input ");
         sc.next();
     }
 
 break;
 case 0:
     break;
 default:
 System.out.println("Please Enter correct Option");
 
 
 
 }
 }
 while(input != 0);
 sc.close();
 user1.dc.close();
 System.out.println("Exiting.....");
 }
 }
