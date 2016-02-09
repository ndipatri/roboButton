base_thickness = 2;
base_width = 80;
base_height = 130;
bottom_wall_height = 30;
wall_thickness = 2;
top_offset = -2;
//top_offset = 10;

$fn=20;


module bottom() {
    color("Green") {
        translate([-(base_width/2),-(base_height/2),0]) {
            cube([base_width, base_height, base_thickness]);
        }
    }
} 

module right_wall() {
    difference() {   
        union() {
            // wall
            translate([-base_width/2, base_height/2-wall_thickness, base_thickness]) {
                color("Red") {
                    cube([base_width, wall_thickness, bottom_wall_height]);
                }
            }
            
            // AC-duct
            translate([-12, 64, 20]) {
                rotate([90,0,0]) {
                    translate([-10, -18, 0]) {
                        cube([20, 15, 10]);
                    }
                }            
            }
        }
        // AC-duct cut-outs
        union() {
            translate([-12,25,0]) {
                translate([0, 42, 24]) {
                    rotate([90,0,0]) {
                        color("Purple") {
                            cylinder(h=25, r=9);
                        }
                    }
                }
                translate([-10, 38, 17]) {
                    rotate([90,0,0]) {
                        color("Yellow") {
                            cube([20, 20, 23]);
                        }
                    }
                }  
                translate([-12, 33, 10]) {
                    rotate([0,90,0]) {
                        color("Green") {
                            cylinder(h=30, r=3);
                        }
                    }
                }   
            }
        }     
    }
}

module corner_column() {
    translate([36, 60, base_thickness]) {
        color("Blue") {
            rotate([0, 0, 90]) {
                cylinder(h=bottom_wall_height, r=4);
            }
        }
    }
}

module corner_bevel() {
    translate([base_width/2+2, base_height/2-6, -5]) {
        rotate([0, 0, 45]) {
            cube([5, 20, base_thickness+bottom_wall_height*5]);
        }
    }
}

module top_bezel_edges() {
    // bezel
    translate([base_width/2, base_width/2-wall_thickness+24, bottom_wall_height + top_offset]) {
        rotate([0, 0, 90]) {
            cube([wall_thickness*3,base_width,base_thickness*2]);
        }
    }
    rotate([0,0,90]) {
        translate([base_width/2, -base_width/2-wall_thickness+1, bottom_wall_height + top_offset]) {
            rotate([0, 0, 90]) {
                cube([wall_thickness*2,base_width*2,base_thickness*2]);
            }
        }   
    }
}

module top_bezel_total() {
    // corner-columns
    translate([base_width/2-3, base_width/2+22, bottom_wall_height + top_offset]) {
        rotate([0, 0, 90]) {
            cylinder(h=base_thickness*2, r=7);
        }
    }
    top_bezel_edges();    
}

module top() {
    difference() {
        union() {
            // transformer push-down
            color("Orange") {
                translate([19, -49, 15]) {
                    cylinder(h=bottom_wall_height-16 + 4 - 8 + 8, r=4);
                }
            }
            
            // relay push-down
            color("Orange") {
                translate([28, 38, 15]) {
                    cylinder(h=18, r=4);
                }
            }
            
            // SerialPort push-down
            //translate([-42-8, -30-18, top_offset + 8 + 10-12]) {
            //    cylinder(h=bottom_wall_height-16 + 12 - 8 + 8, r=4);
            //}
          
            // Bezel so the top fits into the bottom nicely.
            difference() {
                color("Purple") {
                    translate([-(base_width/2),-(base_height/2),bottom_wall_height + 2 + top_offset]) {
                        cube([base_width, base_height, base_thickness*3]);
                    }
                }    
          
                color("Red") {
                    translate([-(base_width/2-9),-(base_height/2-8),bottom_wall_height + -1 + top_offset]) {
                        cube([base_width-18, base_height-16, base_thickness*3]);
                    }
                }   
                
                top_bezel_total();
                mirror([0,1,0]) {
                    top_bezel_total();
                }
                mirror([1,0,0]) {
                    top_bezel_total();
                    mirror([0,1,0]) {
                        top_bezel_total();
                    }
                }   
         
                corner_bevel();
                mirror([0,1,0]) {
                    corner_bevel();
                }
                mirror([1,0,0]) {
                    corner_bevel();
                    mirror([0,1,0]) {
                        corner_bevel();
                    }
                }       
            }
        }
        
        // Top ViewPort
        //translate([-27, -55, bottom_wall_height-1]) {
        //    cube([55, 110, 10]);
        //}
        //translate([-27, -55, bottom_wall_height-5]) {
        //    cube([58, 112, 10]);
        //}
    }  
}

 
 
    

//////////////////////////////////////////////////////////////
// START RENDERING
//////////////////////////////////////////////////////////////

module topAndBottom() {
    difference() {
        union() {
            right_wall();
            mirror([0,1,0]) {
                right_wall();
            }
            // back
            translate([-38, -base_height/2, base_thickness]) {
                rotate([0,0,90]) {
                    cube([128, wall_thickness, bottom_wall_height]);
                }
            }
            
            // front
            translate([40, -base_height/2, base_thickness]) {
                rotate([0,0,90]) {
                    cube([128, wall_thickness, bottom_wall_height]);
                }
            }
            bottom();
                        
            // relay standoffs
            color("Red") {
                translate([6, 19, 2]) {
                    cylinder(h=8, r=4);
                }
                translate([6, 47, 2]) {
                    cylinder(h=8, r=4);
                }
                translate([28, 19, 2]) {
                    cylinder(h=8, r=4);
                }
                translate([28, 47, 2]) {
                    cylinder(h=8, r=4);
                }        
            }
            color("Purple") {
                translate([6, 19, 10]) {
                    cylinder(h=4, r=1);
                }
                translate([6, 47, 10]) {
                    cylinder(h=4, r=1);
                }
                translate([28, 19, 10]) {
                    cylinder(h=4, r=1);
                }
                translate([28, 47, 10]) {
                    cylinder(h=4, r=1);                    
                }  
            }
            
            // transformer standoffs
            color("Red") {
                translate([19, -49, 2]) {
                    cylinder(h=8, r=4);
                }
                translate([12, 5.5, 2]) {
                    cylinder(h=8, r=4);
                }   
                translate([26, 5.5, 2]) {
                    cylinder(h=8, r=4);
                }  
            }
            color("Purple") {
                translate([19, -49, 10]) {
                    cylinder(h=4, r=1.5);
                }
                difference() {
                    translate([26, 5.5, 10]) {
                        cylinder(h=4, r=2);
                    }   
                    translate([24, 1.5, 10]) {
                        cube([4,4,8]);
                    }  
                }   
                difference() {
                    translate([12, 5.5, 10]) {
                        cylinder(h=4, r=2);
                    }   
                    translate([10, 1.5, 10]) {
                        cube([4,4,8]);
                    }  
                }        
            }
            
            // relay standoffs
            difference() {
                color("Yellow") {
                    translate([-20, -25, 2]) {
                        cylinder(h=bottom_wall_height, r=4);
                    }
                    translate([-20, 26, 2]) {
                        cylinder(h=bottom_wall_height, r=4);
                    } 
                }   
                
                color("Orange") {
                    translate([-20, -22, 6]) {
                        cylinder(h=bottom_wall_height, r=2);
                    }
                    translate([-20, 23, 6]) {
                        cylinder(h=bottom_wall_height, r=2);
                    }        
                }              
            }
            
            corner_column();
            mirror([0,1,0]) {
                corner_column();
            }
            mirror([1,0,0]) {
                corner_column();
                mirror([0,1,0]) {
                    corner_column();
                }
            }   
            
            translate([0,0,10]) {
                //top();
            }
        }
       
        // Switch-State LED Top cut-out
        translate([-45, 30, 25]) {
            rotate([0, 90, 0]) {
                cylinder(h=10, r=4);
            }
        }
        // Switch-State LED Bottom cut-out
        translate([-45, 30, 21]) {
            rotate([0, 90, 0]) {
                cylinder(h=10, r=3);
            }
        }
        
        // Switch cut-out
        translate([-45, 45, 21]) {
            rotate([0, 90, 0]) {
                cylinder(h=10, r=4);
            }
        }
        
        // Bean ViewPort
        translate([-43, -20, 26]) {
            rotate([0, 90, 0]) {
                cube([17, 40, 8]);
            }
        }
        translate([-39, -22, 28]) {
            rotate([0, 90, 0]) {
                cube([21, 44, 12]);
            }
        }
       
        // Serial-Port cut-out
        translate([-7, -70, base_thickness]) {
            rotate([0, 0, 90]) {
                cube([20, 10, 3]);
            }
        } 
    
        corner_bevel();
        mirror([0,1,0]) {
            corner_bevel();
        }
        mirror([1,0,0]) {
            corner_bevel();
            mirror([0,1,0]) {
                corner_bevel();
            }
        }
        
    
    }
}

rotate([0,180,0]) {
    //top();
}
topAndBottom();

    



 





